package com.rainan.ledger.ai;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.entity.BizCategory;
import com.rainan.ledger.entity.BizRecord;
import com.rainan.ledger.mapper.BizCategoryMapper;
import com.rainan.ledger.mapper.BizRecordMapper;
import com.rainan.ledger.service.BudgetService;
import com.rainan.ledger.vo.BudgetVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 请求级 AI 工具集：内部持有 userId，不依赖 ThreadLocal，避免 SSE 异步线程丢失 UserContext。
 */
@Slf4j
public class LedgerAiTools {

    private static final int REMARK_MAX_LENGTH = 200;

    private final Long userId;
    private final BizRecordMapper recordMapper;
    private final BizCategoryMapper categoryMapper;
    private final BudgetService budgetService;
    private final ObjectMapper objectMapper;
    private final AtomicBoolean recordCreated = new AtomicBoolean(false);

    public LedgerAiTools(Long userId, BizRecordMapper recordMapper, BizCategoryMapper categoryMapper,
                         BudgetService budgetService, ObjectMapper objectMapper) {
        this.userId = userId;
        this.recordMapper = recordMapper;
        this.categoryMapper = categoryMapper;
        this.budgetService = budgetService;
        this.objectMapper = objectMapper;
    }

    public boolean isRecordCreated() {
        return recordCreated.get();
    }

    @Tool(description = "当用户明确表达记账意图且包含具体金额时调用，将自然语言转换为账单入库。")
    public String createLedgerRecord(
            @ToolParam(description = "1-支出，2-收入") Integer type,
            @ToolParam(description = "必须严格匹配内置13个分类名之一") String categoryName,
            @ToolParam(description = "金额，必须大于0") BigDecimal amount,
            @ToolParam(description = "记账日期 YYYY-MM-DD，未提及则使用今天") String recordDate,
            @ToolParam(description = "消费内容摘要", required = false) String remark) {

        if (type == null || (type != 1 && type != 2)) {
            return "记账失败：type 仅支持 1（支出）或 2（收入）。";
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return "记账失败：金额必须大于 0。";
        }
        BizCategory category = findCategory(categoryName, type);
        if (category == null) {
            return "记账失败：分类「" + safeText(categoryName) + "」不在内置13项分类中，或与收支类型不匹配。可用分类："
                    + allCategoryNames() + "。";
        }

        LocalDate date;
        try {
            date = recordDate == null || recordDate.isBlank() ? LocalDate.now() : LocalDate.parse(recordDate.trim());
        } catch (DateTimeParseException e) {
            return "记账失败：recordDate 必须为 YYYY-MM-DD 格式。";
        }

        BizRecord record = new BizRecord();
        record.setUserId(userId);
        record.setCategoryId(category.getId());
        record.setType(type);
        record.setAmount(LedgerMath.money(amount));
        record.setRecordDate(date);
        record.setRemark(truncateRemark(remark));
        record.setSource(2);
        recordMapper.insert(record);
        recordCreated.set(true);

        return "记账成功：%s %s 元（%s），日期 %s，备注：%s。".formatted(
                category.getName(),
                LedgerMath.money(amount).toPlainString(),
                type == 1 ? "支出" : "收入",
                date,
                record.getRemark().isBlank() ? "无" : record.getRemark());
    }

    @Tool(description = "当用户询问某段时间（如本周、本月、上个月）花了多少钱、某分类累计消费或预算剩余情况时调用。")
    public String queryPeriodSummary(
            @ToolParam(description = "开始日期 YYYY-MM-DD") String startDate,
            @ToolParam(description = "结束日期 YYYY-MM-DD") String endDate,
            @ToolParam(description = "可选，指定分类名", required = false) String categoryName) {

        LocalDate start;
        LocalDate end;
        try {
            start = LocalDate.parse(startDate.trim());
            end = LocalDate.parse(endDate.trim());
        } catch (DateTimeParseException | NullPointerException e) {
            return "查询失败：startDate 与 endDate 必须为 YYYY-MM-DD 格式。";
        }
        if (start.isAfter(end)) {
            return "查询失败：开始日期不能晚于结束日期。";
        }

        BizCategory filterCategory = null;
        if (categoryName != null && !categoryName.isBlank()) {
            filterCategory = findCategoryByName(categoryName.trim());
            if (filterCategory == null) {
                return "查询失败：分类「" + categoryName.trim() + "」不存在。可用分类：" + allCategoryNames() + "。";
            }
        }

        var wrapper = Wrappers.<BizRecord>lambdaQuery()
                .eq(BizRecord::getUserId, userId)
                .ge(BizRecord::getRecordDate, start)
                .le(BizRecord::getRecordDate, end);
        if (filterCategory != null) {
            wrapper.eq(BizRecord::getCategoryId, filterCategory.getId());
        }
        List<BizRecord> records = recordMapper.selectList(wrapper);

        BigDecimal totalExpense = LedgerMath.zero();
        BigDecimal totalIncome = LedgerMath.zero();
        long expenseCount = 0;
        long incomeCount = 0;
        Map<Long, BigDecimal> amountByCategory = new LinkedHashMap<>();
        Map<Long, Long> countByCategory = new LinkedHashMap<>();
        for (BizRecord record : records) {
            BigDecimal amount = LedgerMath.money(record.getAmount());
            if (record.getType() == 1) {
                totalExpense = totalExpense.add(amount);
                expenseCount++;
            } else {
                totalIncome = totalIncome.add(amount);
                incomeCount++;
            }
            amountByCategory.merge(record.getCategoryId(), amount, BigDecimal::add);
            countByCategory.merge(record.getCategoryId(), 1L, Long::sum);
        }

        Map<Long, BizCategory> categories = loadCategories(amountByCategory.keySet());
        List<Map<String, Object>> breakdown = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> entry : amountByCategory.entrySet()) {
            BizCategory category = categories.get(entry.getKey());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("categoryName", category != null ? category.getName() : "");
            item.put("type", category != null ? category.getType() : null);
            item.put("amount", entry.getValue());
            item.put("count", countByCategory.getOrDefault(entry.getKey(), 0L));
            breakdown.add(item);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("startDate", start.toString());
        result.put("endDate", end.toString());
        if (filterCategory != null) {
            result.put("categoryName", filterCategory.getName());
        }
        result.put("totalExpense", totalExpense);
        result.put("totalIncome", totalIncome);
        result.put("balance", totalIncome.subtract(totalExpense));
        result.put("expenseCount", expenseCount);
        result.put("incomeCount", incomeCount);
        result.put("categoryBreakdown", breakdown);
        if (YearMonth.from(start).equals(YearMonth.from(end))) {
            BudgetVO budget = budgetService.getOverview(userId, YearMonth.from(start).toString());
            Map<String, Object> budgetInfo = new LinkedHashMap<>();
            budgetInfo.put("hasBudget", budget.getHasBudget());
            budgetInfo.put("budgetAmount", budget.getBudgetAmount());
            budgetInfo.put("usedAmount", budget.getUsedAmount());
            budgetInfo.put("remainingAmount", budget.getRemainingAmount());
            budgetInfo.put("usageRate", budget.getUsageRate());
            budgetInfo.put("alertLevel", budget.getAlertLevel());
            result.put("budget", budgetInfo);
        }
        return writeJson(result);
    }

    @Tool(description = "当用户询问最近几笔消费记录、核对刚刚是否记账成功或查询某关键词历史账单时调用。")
    public String queryRecentRecords(
            @ToolParam(description = "查询条数，默认10，最大20", required = false) Integer limit,
            @ToolParam(description = "备注关键词", required = false) String keyword) {

        int size = limit == null ? 10 : Math.max(1, Math.min(limit, 20));
        var wrapper = Wrappers.<BizRecord>lambdaQuery()
                .eq(BizRecord::getUserId, userId);
        if (keyword != null && !keyword.isBlank()) {
            wrapper.like(BizRecord::getRemark, keyword.trim());
        }
        wrapper.orderByDesc(BizRecord::getRecordDate).orderByDesc(BizRecord::getId);
        List<BizRecord> records = recordMapper.selectList(wrapper).stream().limit(size).toList();

        Map<Long, BizCategory> categories = loadCategories(
                records.stream().map(BizRecord::getCategoryId).collect(Collectors.toSet()));
        List<Map<String, Object>> items = new ArrayList<>();
        for (BizRecord record : records) {
            BizCategory category = categories.get(record.getCategoryId());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("date", record.getRecordDate().toString());
            item.put("categoryName", category != null ? category.getName() : "");
            item.put("type", record.getType());
            item.put("amount", LedgerMath.money(record.getAmount()));
            item.put("remark", record.getRemark());
            items.add(item);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("count", items.size());
        result.put("records", items);
        return writeJson(result);
    }

    private BizCategory findCategory(String categoryName, Integer type) {
        if (categoryName == null || categoryName.isBlank()) {
            return null;
        }
        return categoryMapper.selectList(Wrappers.<BizCategory>lambdaQuery()
                        .eq(BizCategory::getName, categoryName.trim()))
                .stream()
                .filter(category -> category.getType().equals(type))
                .findFirst()
                .orElse(null);
    }

    private BizCategory findCategoryByName(String categoryName) {
        List<BizCategory> matched = categoryMapper.selectList(Wrappers.<BizCategory>lambdaQuery()
                .eq(BizCategory::getName, categoryName));
        return matched.isEmpty() ? null : matched.get(0);
    }

    private String allCategoryNames() {
        return categoryMapper.selectList(Wrappers.<BizCategory>lambdaQuery()
                        .orderByAsc(BizCategory::getType)
                        .orderByAsc(BizCategory::getSortOrder))
                .stream()
                .map(category -> category.getName() + (category.getType() == 1 ? "(支出)" : "(收入)"))
                .collect(Collectors.joining("、"));
    }

    private Map<Long, BizCategory> loadCategories(java.util.Collection<Long> categoryIds) {
        if (categoryIds.isEmpty()) {
            return Map.of();
        }
        return categoryMapper.selectBatchIds(categoryIds).stream()
                .collect(Collectors.toMap(BizCategory::getId, Function.identity()));
    }

    private String truncateRemark(String remark) {
        if (remark == null) {
            return "";
        }
        String value = remark.trim();
        return value.length() > REMARK_MAX_LENGTH ? value.substring(0, REMARK_MAX_LENGTH) : value;
    }

    private String safeText(String value) {
        return value == null ? "" : value;
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            log.error("Serialize AI tool result failed", e);
            return "查询失败：数据序列化异常。";
        }
    }
}
