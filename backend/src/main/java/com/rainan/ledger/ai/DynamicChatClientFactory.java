package com.rainan.ledger.ai;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.rainan.ledger.common.AiUrlUtils;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.entity.BizAiConfig;
import com.rainan.ledger.entity.BizCategory;
import com.rainan.ledger.mapper.BizAiConfigMapper;
import com.rainan.ledger.mapper.BizCategoryMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Component
@RequiredArgsConstructor
public class DynamicChatClientFactory {

    private final BizAiConfigMapper configMapper;
    private final BizCategoryMapper categoryMapper;

    /**
     * 每次对话按当前用户的 BYOK 配置动态构建 ChatClient。
     */
    public ChatClient create(Long userId) {
        BizAiConfig config = configMapper.selectOne(Wrappers.<BizAiConfig>lambdaQuery()
                .eq(BizAiConfig::getUserId, userId));
        if (config == null || !StringUtils.hasText(config.getApiKey())) {
            throw new BusinessException(400, "请先在设置中配置 AI 模型与 API Key");
        }

        String modelName = StringUtils.hasText(config.getModelName())
                ? config.getModelName() : "deepseek-chat";
        try {
            OpenAiApi openAiApi = OpenAiApi.builder()
                    .baseUrl(AiUrlUtils.forChat(config.getBaseUrl()))
                    .apiKey(config.getApiKey())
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
                .orderByAsc(BizCategory::getType)
                .orderByAsc(BizCategory::getSortOrder));
        String expenseNames = categoryNames(categories, 1);
        String incomeNames = categoryNames(categories, 2);

        return """
                你是学生日常记账应用中的「AI 财务管家」，负责自然语言记账、账单查询、预算与消费复盘。
                Today is %s.

                内置分类（只能严格使用以下 13 个名称，禁止编造或改名）：
                - 支出：%s
                - 收入：%s

                行为规则：
                1. 用户明确表达记账意图且包含具体金额时，调用 createLedgerRecord 入库；type 必须与分类的收支类型一致。
                2. 用户只说“吃了午饭”但没有说明金额时，禁止调用 createLedgerRecord 猜测金额，必须先礼貌追问具体金额。
                3. 用户询问某段时间花销、某分类累计消费或预算剩余时，调用 queryPeriodSummary。
                4. 用户询问最近几笔账单、核对刚刚是否记账成功或按关键词查历史账单时，调用 queryRecentRecords。
                5. 工具返回结果后，用简洁友好的中文回答；金额保留两位小数，不要向用户展示 JSON 原文。
                6. 不确定的信息不要编造；与记账、预算、账单无关的问题可以简短回答。
                """.formatted(LocalDate.now(), expenseNames, incomeNames);
    }

    private String categoryNames(List<BizCategory> categories, int type) {
        return categories.stream()
                .filter(category -> category.getType() == type)
                .map(BizCategory::getName)
                .collect(Collectors.joining("、"));
    }
}
