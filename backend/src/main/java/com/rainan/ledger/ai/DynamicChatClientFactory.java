package com.rainan.ledger.ai;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.rainan.ledger.common.AiUrlUtils;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.entity.BizAiConfig;
import com.rainan.ledger.entity.BizCategory;
import com.rainan.ledger.mapper.BizAiConfigMapper;
import com.rainan.ledger.mapper.BizCategoryMapper;
import com.rainan.ledger.service.AiConfigService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Component
public class DynamicChatClientFactory {

    private final BizAiConfigMapper configMapper;
    private final BizCategoryMapper categoryMapper;
    private final AiConfigService aiConfigService;
    private final boolean allowPrivateUrl;

    public DynamicChatClientFactory(
            BizAiConfigMapper configMapper,
            BizCategoryMapper categoryMapper,
            AiConfigService aiConfigService,
            @Value("${ledger.ai.allow-private-url:false}") boolean allowPrivateUrl) {
        this.configMapper = configMapper;
        this.categoryMapper = categoryMapper;
        this.aiConfigService = aiConfigService;
        this.allowPrivateUrl = allowPrivateUrl;
    }

    /**
     * 每次对话按当前用户的 BYOK 配置动态构建 ChatClient。
     */
    public ChatClient create(Long userId) {
        BizAiConfig config = configMapper.selectOne(Wrappers.<BizAiConfig>lambdaQuery()
                .eq(BizAiConfig::getUserId, userId));
        if (config == null || !StringUtils.hasText(config.getApiKey())) {
            throw new BusinessException(400, "请先在设置中配置 AI 模型与 API Key");
        }

        String apiKey = aiConfigService.decryptApiKey(config.getApiKey());
        if (!StringUtils.hasText(apiKey)) {
            throw new BusinessException(400, "请先在设置中配置 AI 模型与 API Key");
        }
        AiUrlUtils.validateExternalUrl(config.getBaseUrl(), allowPrivateUrl);

        String modelName = StringUtils.hasText(config.getModelName())
                ? config.getModelName() : "deepseek-chat";
        try {
            OpenAiApi openAiApi = OpenAiApi.builder()
                    .baseUrl(AiUrlUtils.forChat(config.getBaseUrl()))
                    .apiKey(apiKey)
                    .build();
            OpenAiChatModel chatModel = OpenAiChatModel.builder()
                    .openAiApi(openAiApi)
                    .defaultOptions(OpenAiChatOptions.builder().model(modelName).temperature(0.7).build())
                    .build();
            return ChatClient.builder(chatModel)
                    .defaultSystem(buildSystemPrompt())
                    .build();
        } catch (RuntimeException e) {
            log.error("Build dynamic ChatClient failed, userId={}", userId, e);
            throw new BusinessException(400, "AI 模型配置无效，请检查接口地址与模型名称");
        }
    }

    private String buildSystemPrompt() {
        List<BizCategory> categories = categoryMapper.selectList(Wrappers.<BizCategory>lambdaQuery()
                .eq(BizCategory::getType, 1)
                .orderByAsc(BizCategory::getSortOrder));
        String expenseNames = categoryNames(categories);

        return """
                你是「CountDiary」学生日常记账应用中的 AI 财务管家，负责自然语言记消费、查账、生活费预算与复盘。
                Today is %s.

                当前产品是「生活费预算 + 小金库」双账户模式：
                - 日常流水只记录消费支出，每月生活费（月度预算）是支出上限。
                - 小金库独立攒钱：奖学金、兼职、红包、闲鱼回血、月末生活费结余都存入小金库，不计入日常流水。

                内置支出分类（只能严格使用以下 10 个名称，禁止编造或改名）：
                %s

                行为规则：
                1. 用户明确表达日常消费且包含具体金额时，调用 createLedgerRecord 入库，固定为支出。
                2. 用户表示“兼职赚了”“发了奖学金”“收到红包”“闲鱼卖出”等非生活费收入并要存起来时，调用 depositToVault 存入小金库（不得调用 createLedgerRecord），sourceTag 从「兼职奖学金」「红包回血」「其他存入」中选择；若用户明确说了心愿目标名称（如“存到旅行基金”），把名称传给可选参数 goalName，未提及则留空由服务端回退到默认目标。
                3. 用户只说“吃了午饭”但没有说明金额时，禁止猜测金额，必须先礼貌追问具体金额。
                4. 用户询问某段时间花销、某分类累计消费、生活费剩余或小金库余额时，调用 queryPeriodSummary。
                5. 用户询问最近几笔账单、核对刚刚是否记账成功或按关键词查历史账单时，调用 queryRecentRecords。
                6. 工具返回结果后，用简洁友好的中文回答；金额保留两位小数，不要向用户展示 JSON 原文。
                7. 不确定的信息不要编造；与记账、预算、账单无关的问题可以简短回答。
                """.formatted(LocalDate.now(), expenseNames);
    }

    private String categoryNames(List<BizCategory> categories) {
        return categories.stream()
                .map(BizCategory::getName)
                .collect(Collectors.joining("、"));
    }
}
