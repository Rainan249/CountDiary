package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rainan.ledger.ai.DynamicChatClientFactory;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.entity.BizCategory;
import com.rainan.ledger.entity.BizRecord;
import com.rainan.ledger.mapper.BizCategoryMapper;
import com.rainan.ledger.mapper.BizRecordMapper;
import com.rainan.ledger.vo.RecordVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiQuickRecordService {

    private static final Pattern AMOUNT_PATTERN = Pattern.compile("(\\d+(?:\\.\\d{1,2})?)");

    private final DynamicChatClientFactory chatClientFactory;
    private final BizCategoryMapper categoryMapper;
    private final BizRecordMapper recordMapper;
    private final UserActivityService userActivityService;
    private final ObjectMapper objectMapper;

    @Transactional
    public RecordVO parseAndSave(String rawText) {
        Long userId = UserContext.requireCurrentUserId();
        String text = rawText == null ? "" : rawText.trim();
        if (text.isEmpty()) {
            throw new BusinessException(400, "请输入记账描述");
        }

        List<BizCategory> categories = categoryMapper.selectList(Wrappers.<BizCategory>lambdaQuery()
                .eq(BizCategory::getType, 1)
                .and(w -> w.isNull(BizCategory::getUserId).or().eq(BizCategory::getUserId, userId))
                .orderByDesc(BizCategory::getIsSystem)
                .orderByAsc(BizCategory::getSortOrder)
                .orderByAsc(BizCategory::getId));
        if (categories.isEmpty()) {
            throw new BusinessException(500, "系统支出分类未初始化");
        }

        ParsedDraft aiDraft = tryParseWithAi(userId, text, categories);
        final ParsedDraft draft = aiDraft != null ? aiDraft : parseWithRules(text, categories);

        if (draft.amount == null || draft.amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(400, "未能识别有效金额，请补充数字金额（如：食堂午饭 18.5）");
        }

        BizCategory matched = categories.stream()
                .filter(c -> c.getId().equals(draft.categoryId))
                .findFirst()
                .orElse(categories.get(categories.size() - 1));

        BizRecord record = new BizRecord();
        record.setUserId(userId);
        record.setCategoryId(matched.getId());
        record.setType(1);
        record.setAmount(LedgerMath.money(draft.amount));
        record.setRecordDate(draft.recordDate != null ? draft.recordDate : LocalDate.now());
        record.setRemark(draft.remark != null && !draft.remark.isBlank() ? draft.remark : text);
        record.setMoodTag(draft.moodTag);
        record.setSource(2);
        recordMapper.insert(record);
        userActivityService.touch(userId);
        return RecordVO.from(record, matched);
    }

    /**
     * 对话流式模式兜底：当轻量模型未触发 Tool Calling 但口头确认已记账时，用规则快速解析并落库，确保前端可打印小票且流水不丢失。
     */
    @Transactional
    public RecordVO saveFromChatFallback(Long userId, String userText, String assistantReply) {
        String text = userText == null ? "" : userText.trim();
        if (text.isEmpty()) {
            return null;
        }
        List<BizCategory> categories = categoryMapper.selectList(Wrappers.<BizCategory>lambdaQuery()
                .eq(BizCategory::getType, 1)
                .and(w -> w.isNull(BizCategory::getUserId).or().eq(BizCategory::getUserId, userId))
                .orderByDesc(BizCategory::getIsSystem)
                .orderByAsc(BizCategory::getSortOrder)
                .orderByAsc(BizCategory::getId));
        if (categories.isEmpty()) {
            return null;
        }

        ParsedDraft draft = parseWithRules(text, categories);
        if (draft.amount == null || draft.amount.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        BigDecimal maxAmount = new BigDecimal("99999999.99");
        if (LedgerMath.money(draft.amount).compareTo(maxAmount) > 0) {
            return null;
        }

        String combinedHint = text + " " + (assistantReply == null ? "" : assistantReply);
        Long matchedCatId = matchCategoryId(text, categories);
        BizCategory matched = categories.stream()
                .filter(c -> c.getId().equals(matchedCatId))
                .findFirst()
                .orElseGet(() -> {
                    Long replyCatId = matchCategoryId(combinedHint, categories);
                    return categories.stream()
                            .filter(c -> c.getId().equals(replyCatId))
                            .findFirst()
                            .orElse(categories.get(categories.size() - 1));
                });

        String cleanRemark = cleanChatRemark(text);
        BizRecord record = new BizRecord();
        record.setUserId(userId);
        record.setCategoryId(matched.getId());
        record.setType(1);
        record.setAmount(LedgerMath.money(draft.amount));
        record.setRecordDate(draft.recordDate != null ? draft.recordDate : LocalDate.now());
        record.setRemark(cleanRemark.isBlank() ? text : cleanRemark);
        record.setMoodTag(draft.moodTag);
        record.setSource(2);
        recordMapper.insert(record);
        userActivityService.touch(userId);
        return RecordVO.from(record, matched);
    }

    private String cleanChatRemark(String text) {
        String cleaned = text
                .replaceAll("(帮我记一笔|帮我记|记一笔|记账|花了|花费|消费了|消费|买了|支付了|付了)", "")
                .replaceAll("\\d+(?:\\.\\d{1,2})?\\s*(?:元|块钱|块|rmb|RMB|￥|¥)?", "")
                .replaceAll("[，。,.！!？?：:]+", " ")
                .trim();
        return cleaned.length() > 60 ? cleaned.substring(0, 60) : cleaned;
    }

    private ParsedDraft tryParseWithAi(Long userId, String text, List<BizCategory> categories) {
        try {
            ChatClient client = chatClientFactory.create(userId);
            String catList = categories.stream()
                    .map(c -> c.getId() + ":" + c.getName())
                    .reduce((a, b) -> a + ", " + b)
                    .orElse("");
            String prompt = "请将下面学生记账一句话解析为严格JSON（不要Markdown代码块），字段："
                    + "categoryId(数字,从[" + catList + "]选最匹配的),"
                    + "amount(数字,大于0),"
                    + "recordDate(YYYY-MM-DD,今天是" + LocalDate.now() + "),"
                    + "remark(简短备注),"
                    + "moodTag(可选: 刚需/社交/犒劳/冲动 或 null)。\n"
                    + "原话：" + text;
            String reply = client.prompt().user(prompt).call().content();
            if (reply == null || reply.isBlank()) {
                return null;
            }
            String json = extractJsonObject(reply);
            if (json == null) {
                return null;
            }
            JsonNode node = objectMapper.readTree(json);
            ParsedDraft draft = new ParsedDraft();
            if (node.hasNonNull("categoryId")) {
                draft.categoryId = node.get("categoryId").asLong();
            }
            if (node.hasNonNull("amount")) {
                draft.amount = new BigDecimal(node.get("amount").asText());
            }
            if (node.hasNonNull("recordDate")) {
                draft.recordDate = LocalDate.parse(node.get("recordDate").asText());
            }
            if (node.hasNonNull("remark")) {
                draft.remark = node.get("remark").asText();
            }
            if (node.hasNonNull("moodTag")) {
                String tag = node.get("moodTag").asText().trim();
                if (List.of("刚需", "社交", "犒劳", "冲动").contains(tag)) {
                    draft.moodTag = tag;
                }
            }
            return draft;
        } catch (Exception e) {
            log.warn("AI quick-record parse failed, fallback to rule parser: {}", e.getMessage());
            return null;
        }
    }

    private ParsedDraft parseWithRules(String text, List<BizCategory> categories) {
        ParsedDraft draft = new ParsedDraft();
        Matcher matcher = AMOUNT_PATTERN.matcher(text);
        if (matcher.find()) {
            draft.amount = new BigDecimal(matcher.group(1));
        }

        LocalDate today = LocalDate.now();
        if (text.contains("前天")) {
            draft.recordDate = today.minusDays(2);
        } else if (text.contains("昨天")) {
            draft.recordDate = today.minusDays(1);
        } else {
            draft.recordDate = today;
        }

        draft.categoryId = matchCategoryId(text, categories);
        draft.moodTag = matchMoodTag(text);
        draft.remark = text;
        return draft;
    }

    private Long matchCategoryId(String text, List<BizCategory> categories) {
        String[][] keywordGroups = {
                {"餐饮美食", "食堂", "午饭", "晚饭", "早饭", "早餐", "午餐", "晚餐", "外卖", "烧烤", "火锅", "面", "饭", "夜宵", "吃"},
                {"零食饮料", "奶茶", "咖啡", "瑞幸", "星巴克", "蜜雪", "可乐", "零食", "面包", "甜品", "水果"},
                {"交通出行", "地铁", "公交", "打车", "滴滴", "高铁", "火车", "车费", "单车", "骑车"},
                {"学习资料", "书", "教材", "打印", "资料", "文具", "课程", "网课", "报名"},
                {"生活日用", "纸巾", "洗衣", "洗发", "牙膏", "超市", "日用", "校园网", "话费", "水电"},
                {"休闲娱乐", "电影", "游戏", "充值", "KTV", "剧本杀", "台球", "门票", "会员"},
                {"服饰美妆", "衣服", "裤子", "鞋", "护肤", "化妆品", "口红", "理发"},
                {"医疗健康", "药", "医院", "体检", "感冒", "挂号", "创可贴"},
                {"人情社交", "聚餐", "拼单", "礼物", "红包", "请客", "室友", "同学"}
        };
        for (String[] group : keywordGroups) {
            String catName = group[0];
            for (int i = 1; i < group.length; i++) {
                if (text.contains(group[i])) {
                    return categories.stream()
                            .filter(c -> c.getName().equals(catName))
                            .map(BizCategory::getId)
                            .findFirst()
                            .orElse(categories.get(0).getId());
                }
            }
        }
        return categories.get(categories.size() - 1).getId();
    }

    private String matchMoodTag(String text) {
        if (text.contains("冲动") || text.contains("剁手") || text.contains("盲盒")) return "冲动";
        if (text.contains("拼单") || text.contains("聚餐") || text.contains("室友") || text.contains("请客")) return "社交";
        if (text.contains("犒劳") || text.contains("吃顿好的") || text.contains("奶茶") || text.contains("咖啡")) return "犒劳";
        if (text.contains("食堂") || text.contains("校园网") || text.contains("打印") || text.contains("教材")) return "刚需";
        return null;
    }

    private String extractJsonObject(String raw) {
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return raw.substring(start, end + 1);
        }
        return null;
    }

    private static class ParsedDraft {
        Long categoryId;
        BigDecimal amount;
        LocalDate recordDate;
        String remark;
        String moodTag;
    }
}
