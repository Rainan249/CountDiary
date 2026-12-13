package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rainan.ledger.ai.DynamicChatClientFactory;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.dto.BudgetSuggestionRequest;
import com.rainan.ledger.entity.BizBudget;
import com.rainan.ledger.entity.BizCategory;
import com.rainan.ledger.entity.BizRecord;
import com.rainan.ledger.mapper.BizBudgetMapper;
import com.rainan.ledger.mapper.BizCategoryMapper;
import com.rainan.ledger.mapper.BizRecordMapper;
import com.rainan.ledger.vo.BudgetSuggestionItemVO;
import com.rainan.ledger.vo.BudgetSuggestionVO;
import com.rainan.ledger.vo.MonthlyComparisonVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 基于近 6 个月账单分类开销，调用当前用户配置的模型生成分类月度预算建议。
 * 金额汇总全部在 Java 层用 BigDecimal 完成。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiBudgetSuggestionService {

    private static final int HISTORY_MONTHS = 6;
    private static final String JSON_FORMAT = """
            {"summary":"一句话总结建议依据","categories":[{"categoryName":"餐饮美食","suggestedAmount":600.00,"reason":"近月均开销较高，按食堂为主适度压缩"}]}""";

    private final BizRecordMapper recordMapper;
    private final BizCategoryMapper categoryMapper;
    private final BizBudgetMapper budgetMapper;
    private final DynamicChatClientFactory chatClientFactory;
    private final ObjectMapper objectMapper;

    public BudgetSuggestionVO suggest(BudgetSuggestionRequest request) {
        Long userId = UserContext.requireCurrentUserId();
        YearMonth targetMonth = LedgerMath.parseMonth(request.getTargetMonth());
        YearMonth endMonth = targetMonth.isAfter(YearMonth.now()) ? YearMonth.now() : targetMonth;
        YearMonth startMonth = endMonth.minusMonths(HISTORY_MONTHS - 1L);

        List<BizRecord> records = recordMapper.selectList(Wrappers.<BizRecord>lambdaQuery()
                .eq(BizRecord::getUserId, userId)
                .eq(BizRecord::getType, 1)
                .ge(BizRecord::getRecordDate, startMonth.atDay(1))
                .le(BizRecord::getRecordDate, endMonth.atEndOfMonth()));
        if (records.isEmpty()) {
            throw new BusinessException(400, "近 6 个月暂无支出记录，先记几笔账再让 AI 制定预算吧");
        }

        Map<Long, BigDecimal> totalByCategory = new HashMap<>();
        Map<Long, Long> countByCategory = new HashMap<>();
        Map<YearMonth, BigDecimal> expenseByMonth = new HashMap<>();
        Set<YearMonth> activeMonths = new HashSet<>();
        BigDecimal targetMonthSpent = LedgerMath.zero();
        BigDecimal historyTotal = LedgerMath.zero();
        for (BizRecord record : records) {
            BigDecimal amount = LedgerMath.money(record.getAmount());
            YearMonth recordMonth = YearMonth.from(record.getRecordDate());
            totalByCategory.merge(record.getCategoryId(), amount, BigDecimal::add);
            countByCategory.merge(record.getCategoryId(), 1L, Long::sum);
            expenseByMonth.merge(recordMonth, amount, BigDecimal::add);
            activeMonths.add(recordMonth);
            historyTotal = historyTotal.add(amount);
            if (recordMonth.equals(targetMonth)) {
                targetMonthSpent = targetMonthSpent.add(amount);
            }
        }

        int historyMonths = Math.max(1, activeMonths.size());
        Map<Long, BigDecimal> averageByCategory = new HashMap<>();
        for (Map.Entry<Long, BigDecimal> entry : totalByCategory.entrySet()) {
            averageByCategory.put(entry.getKey(),
                    LedgerMath.divide(entry.getValue(), historyMonths));
        }

        List<MonthlyComparisonVO> comparison = buildMonthlyComparison(userId, startMonth, expenseByMonth);

        List<BizCategory> categories = categoryMapper.selectList(Wrappers.<BizCategory>lambdaQuery()
                .eq(BizCategory::getType, 1)
                .and(w -> w.isNull(BizCategory::getUserId).or().eq(BizCategory::getUserId, userId))
                .orderByDesc(BizCategory::getIsSystem)
                .orderByAsc(BizCategory::getSortOrder)
                .orderByAsc(BizCategory::getId));

        ChatClient chatClient = chatClientFactory.create(userId);
        String content;
        try {
            content = chatClient.prompt()
                    .user(buildPrompt(targetMonth, startMonth, endMonth, historyMonths, historyTotal,
                            categories, totalByCategory, countByCategory, averageByCategory,
                            comparison, targetMonthSpent))
                    .call()
                    .content();
        } catch (RuntimeException e) {
            log.error("Generate AI budget suggestion failed, userId={}, month={}", userId, targetMonth, e);
            throw new BusinessException(500, "AI 预算建议生成失败，请检查模型配置或稍后重试");
        }
        if (!StringUtils.hasText(content)) {
            throw new BusinessException(500, "AI 预算建议生成失败，请稍后重试");
        }

        return parseSuggestion(targetMonth, historyMonths, categories, averageByCategory, content);
    }

    private List<MonthlyComparisonVO> buildMonthlyComparison(Long userId, YearMonth startMonth,
                                                             Map<YearMonth, BigDecimal> expenseByMonth) {
        List<String> monthKeys = new ArrayList<>(HISTORY_MONTHS);
        for (int index = 0; index < HISTORY_MONTHS; index++) {
            monthKeys.add(startMonth.plusMonths(index).toString());
        }
        Map<String, BigDecimal> budgetByMonth = new HashMap<>();
        List<BizBudget> budgets = budgetMapper.selectList(Wrappers.<BizBudget>lambdaQuery()
                .eq(BizBudget::getUserId, userId)
                .in(BizBudget::getTargetMonth, monthKeys));
        for (BizBudget budget : budgets) {
            budgetByMonth.put(budget.getTargetMonth(), LedgerMath.money(budget.getAmount()));
        }

        List<MonthlyComparisonVO> comparison = new ArrayList<>(HISTORY_MONTHS);
        for (int index = 0; index < HISTORY_MONTHS; index++) {
            YearMonth month = startMonth.plusMonths(index);
            comparison.add(new MonthlyComparisonVO(
                    month.toString(),
                    budgetByMonth.getOrDefault(month.toString(), LedgerMath.zero()),
                    LedgerMath.money(expenseByMonth.getOrDefault(month, LedgerMath.zero()))));
        }
        return comparison;
    }

    private BudgetSuggestionVO parseSuggestion(YearMonth targetMonth, int historyMonths,
                                               List<BizCategory> categories,
                                               Map<Long, BigDecimal> averageByCategory,
                                               String content) {
        JsonNode root;
        try {
            root = objectMapper.readTree(extractJson(content));
        } catch (Exception e) {
            log.warn("Parse AI budget suggestion failed, content={}", content, e);
            throw new BusinessException(500, "AI 预算建议解析失败，请稍后重试");
        }

        Map<String, BizCategory> categoryByName = categories.stream()
                .collect(Collectors.toMap(BizCategory::getName, Function.identity(), (left, right) -> left));
        Map<Long, BizCategory> categoryById = categories.stream()
                .collect(Collectors.toMap(BizCategory::getId, Function.identity()));

        List<BudgetSuggestionItemVO> items = new ArrayList<>();
        Set<Long> usedCategoryIds = new HashSet<>();
        JsonNode categoryNodes = root.path("categories");
        if (!categoryNodes.isArray()) {
            categoryNodes = root.path("items");
        }
        if (!categoryNodes.isArray() && root.isArray()) {
            categoryNodes = root;
        }
        if (categoryNodes.isArray()) {
            for (JsonNode node : categoryNodes) {
                BizCategory category = resolveCategory(node, categoryByName, categoryById);
                if (category == null || !usedCategoryIds.add(category.getId())) {
                    continue;
                }
                BigDecimal suggestedAmount = readAmount(node.path("suggestedAmount"));
                if (suggestedAmount == null || suggestedAmount.signum() <= 0) {
                    continue;
                }
                String reason = node.path("reason").asText("").trim();
                items.add(new BudgetSuggestionItemVO(
                        category.getId(),
                        category.getName(),
                        category.getIcon(),
                        category.getColor(),
                        averageByCategory.getOrDefault(category.getId(), LedgerMath.zero()),
                        LedgerMath.money(suggestedAmount),
                        reason));
            }
        }
        if (items.isEmpty()) {
            log.warn("AI budget suggestion has no valid category, content={}", content);
            throw new BusinessException(500, "AI 预算建议解析失败，请稍后重试");
        }
        items.sort(Comparator.comparing(BudgetSuggestionItemVO::getSuggestedAmount).reversed()
                .thenComparing(BudgetSuggestionItemVO::getCategoryId));

        BigDecimal totalSuggested = LedgerMath.zero();
        for (BudgetSuggestionItemVO item : items) {
            totalSuggested = totalSuggested.add(item.getSuggestedAmount());
        }

        String summary = root.path("summary").asText("").trim();
        if (!StringUtils.hasText(summary)) {
            summary = "基于近 %d 个月的分类开销生成".formatted(historyMonths);
        }
        return new BudgetSuggestionVO(targetMonth.toString(), LedgerMath.money(totalSuggested),
                historyMonths, summary, items);
    }

    private BizCategory resolveCategory(JsonNode node, Map<String, BizCategory> categoryByName,
                                        Map<Long, BizCategory> categoryById) {
        String name = node.path("categoryName").asText("").trim();
        if (!StringUtils.hasText(name)) {
            name = node.path("name").asText("").trim();
        }
        if (!StringUtils.hasText(name)) {
            name = node.path("category").asText("").trim();
        }
        if (StringUtils.hasText(name)) {
            BizCategory category = categoryByName.get(name);
            if (category == null) {
                category = categoryByName.get(name.replaceAll("\\s+", ""));
            }
            if (category != null) {
                return category;
            }
        }
        if (node.hasNonNull("categoryId")) {
            long id = node.path("categoryId").asLong(-1);
            return categoryById.get(id);
        }
        if (node.hasNonNull("id")) {
            long id = node.path("id").asLong(-1);
            return categoryById.get(id);
        }
        return null;
    }

    private BigDecimal readAmount(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        try {
            if (node.isNumber()) {
                return node.decimalValue();
            }
            String text = node.asText("").replace("元", "").replace(",", "").trim();
            return StringUtils.hasText(text) ? new BigDecimal(text) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String extractJson(String content) {
        String text = content.trim();
        int objStart = text.indexOf('{');
        int objEnd = text.lastIndexOf('}');
        int arrStart = text.indexOf('[');
        int arrEnd = text.lastIndexOf(']');

        boolean hasValidObj = objStart >= 0 && objEnd > objStart;
        boolean hasValidArr = arrStart >= 0 && arrEnd > arrStart;

        if (hasValidArr && (!hasValidObj || (arrStart < objStart && arrEnd > objEnd))) {
            return text.substring(arrStart, arrEnd + 1);
        }
        if (hasValidObj) {
            return text.substring(objStart, objEnd + 1);
        }
        throw new IllegalArgumentException("No JSON object or array in AI response");
    }

    private String buildPrompt(YearMonth targetMonth, YearMonth startMonth, YearMonth endMonth,
                               int historyMonths, BigDecimal historyTotal,
                               List<BizCategory> categories,
                               Map<Long, BigDecimal> totalByCategory,
                               Map<Long, Long> countByCategory,
                               Map<Long, BigDecimal> averageByCategory,
                               List<MonthlyComparisonVO> comparison,
                               BigDecimal targetMonthSpent) {
        StringBuilder history = new StringBuilder();
        for (BizCategory category : categories) {
            BigDecimal total = totalByCategory.get(category.getId());
            if (total == null || total.signum() <= 0) {
                continue;
            }
            history.append("- %s：合计 %s 元，月均 %s 元，共 %d 笔\n".formatted(
                    category.getName(), LedgerMath.money(total).toPlainString(),
                    averageByCategory.getOrDefault(category.getId(), LedgerMath.zero()).toPlainString(),
                    countByCategory.getOrDefault(category.getId(), 0L)));
        }

        StringBuilder comparisonText = new StringBuilder();
        for (MonthlyComparisonVO item : comparison) {
            comparisonText.append("- %s：预算 %s 元，实际支出 %s 元\n".formatted(
                    item.getMonth(), item.getBudget().toPlainString(), item.getExpense().toPlainString()));
        }

        String categoryNames = categories.stream().map(BizCategory::getName)
                .collect(Collectors.joining("、"));
        String totalLine = "统计窗口 %s 至 %s，共 %d 个有账单的自然月，累计支出 %s 元，月均 %s 元".formatted(
                startMonth, endMonth, historyMonths, historyTotal.toPlainString(),
                LedgerMath.divide(historyTotal, historyMonths).toPlainString());

        return """
                你是「CountDiary」学生记账应用中的 AI 财务管家。现在请为 %d 年 %d 月制定一份分类月度生活费预算建议。
                学生用户生活费有限，建议要务实、可执行，不能为了省钱把刚需压到不合理的水平。

                ## 历史数据
                %s
                %s
                ## 近 6 个月预算与支出对比
                %s
                - 目标月截至今天已支出：%s 元

                ## 可选分类（只能使用以下名称，禁止新增或改名）
                %s

                ## 输出要求
                1. 只输出一个 JSON 对象，不要 Markdown 代码块、不要解释文字。
                2. 只为历史数据中有开销的分类给出建议；suggestedAmount 必须大于 0，保留两位小数。
                3. suggestedAmount 参考该分类月均开销，结合学生身份给出适度收紧后的目标；所有分类建议合计不要超过历史月均总支出的 110%%。
                4. reason 用 20-40 个汉字说明依据，必须引用该分类的历史月均或消费特点。
                5. summary 用一句话概括整体预算策略。
                6. 严格使用以下 JSON 结构：
                %s
                """.formatted(targetMonth.getYear(), targetMonth.getMonthValue(),
                totalLine, history, comparisonText, targetMonthSpent.toPlainString(),
                categoryNames, JSON_FORMAT);
    }
}
