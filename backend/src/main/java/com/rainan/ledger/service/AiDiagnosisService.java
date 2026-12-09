package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rainan.ledger.ai.DynamicChatClientFactory;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.dto.DiagnosisRequest;
import com.rainan.ledger.entity.BizAiReport;
import com.rainan.ledger.entity.BizRecord;
import com.rainan.ledger.mapper.BizAiReportMapper;
import com.rainan.ledger.mapper.BizRecordMapper;
import com.rainan.ledger.vo.BudgetVO;
import com.rainan.ledger.vo.CategoryRankingVO;
import com.rainan.ledger.vo.DiagnosisReportVO;
import com.rainan.ledger.vo.MonthlyOverviewVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiDiagnosisService {

    private final BizAiReportMapper reportMapper;
    private final BizRecordMapper recordMapper;
    private final AnalyticsService analyticsService;
    private final BudgetService budgetService;
    private final DynamicChatClientFactory chatClientFactory;

    public DiagnosisReportVO generate(DiagnosisRequest request) {
        Long userId = UserContext.requireCurrentUserId();
        YearMonth month = LedgerMath.parseMonth(request.getMonth());
        boolean forceRefresh = Boolean.TRUE.equals(request.getForceRefresh());

        if (!forceRefresh) {
            BizAiReport cached = findLatest(userId, month, LocalDate.now());
            if (cached != null) {
                return toVO(cached);
            }
        }

        MonthlyOverviewVO overview = analyticsService.overview(month.toString());
        BudgetVO budget = budgetService.getOverview(month.toString());
        int zeroExpenseDays = overview.getZeroExpenseDays();
        List<CategoryRankingVO> ranking = analyticsService.categoryRanking(month.atDay(1), month.atEndOfMonth());
        MonthlyOverviewVO previousOverview = analyticsService.overview(month.minusMonths(1).toString());
        BizRecord maxExpense = findMaxExpense(userId, month);

        ChatClient chatClient = chatClientFactory.create(userId);
        String content;
        try {
            content = chatClient.prompt()
                    .user(buildPrompt(month, overview, budget, zeroExpenseDays, ranking, previousOverview, maxExpense))
                    .call()
                    .content();
        } catch (RuntimeException e) {
            log.error("Generate AI diagnosis failed, userId={}, month={}", userId, month, e);
            throw new BusinessException(500, "AI 诊断报告生成失败，请检查模型配置或稍后重试");
        }
        if (!StringUtils.hasText(content)) {
            throw new BusinessException(500, "AI 诊断报告生成失败，请稍后重试");
        }

        BizAiReport report = new BizAiReport();
        report.setUserId(userId);
        report.setTargetMonth(month.toString());
        report.setContent(content.trim());
        reportMapper.insert(report);
        return toVO(report);
    }

    public DiagnosisReportVO latest(String month) {
        YearMonth targetMonth = LedgerMath.parseMonth(month);
        BizAiReport report = findLatest(UserContext.requireCurrentUserId(), targetMonth, null);
        return report == null ? null : toVO(report);
    }

    private BizAiReport findLatest(Long userId, YearMonth month, LocalDate createdSince) {
        LambdaQueryWrapper<BizAiReport> wrapper = Wrappers.<BizAiReport>lambdaQuery()
                .eq(BizAiReport::getUserId, userId)
                .eq(BizAiReport::getTargetMonth, month.toString());
        if (createdSince != null) {
            wrapper.ge(BizAiReport::getCreatedAt, createdSince.atStartOfDay());
        }
        wrapper.orderByDesc(BizAiReport::getCreatedAt).orderByDesc(BizAiReport::getId);
        List<BizAiReport> reports = reportMapper.selectPage(new Page<>(1, 1, false), wrapper).getRecords();
        return reports.isEmpty() ? null : reports.get(0);
    }

    private BizRecord findMaxExpense(Long userId, YearMonth month) {
        List<BizRecord> records = recordMapper.selectList(Wrappers.<BizRecord>lambdaQuery()
                .eq(BizRecord::getUserId, userId)
                .eq(BizRecord::getType, 1)
                .ge(BizRecord::getRecordDate, month.atDay(1))
                .le(BizRecord::getRecordDate, month.atEndOfMonth()));
        return records.stream()
                .max(Comparator.comparing((BizRecord r) -> LedgerMath.money(r.getAmount()))
                        .thenComparing(BizRecord::getRecordDate, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(BizRecord::getId, Comparator.nullsFirst(Comparator.naturalOrder())))
                .orElse(null);
    }

    private DiagnosisReportVO toVO(BizAiReport report) {
        return new DiagnosisReportVO(report.getId(), report.getTargetMonth(), report.getContent(),
                report.getCreatedAt());
    }

    private String buildPrompt(YearMonth month, MonthlyOverviewVO overview, BudgetVO budget,
                               int zeroExpenseDays, List<CategoryRankingVO> ranking,
                               MonthlyOverviewVO previousOverview, BizRecord maxExpense) {
        String topCategories = ranking.stream()
                .limit(5)
                .map(item -> "%s：%s 元（%s 笔，占 %s%%）".formatted(item.getCategoryName(),
                        item.getTotalAmount().toPlainString(), item.getCount(), item.getExpenseRatio().toPlainString()))
                .collect(Collectors.joining("\n"));
        if (topCategories.isBlank()) {
            topCategories = "本月暂无支出分类数据";
        }

        String maxExpenseText;
        if (maxExpense == null) {
            maxExpenseText = "本月暂无支出记录";
        } else {
            Map<Long, String> categoryNames = ranking.stream()
                    .collect(Collectors.toMap(CategoryRankingVO::getCategoryId, CategoryRankingVO::getCategoryName,
                            (left, right) -> left));
            String categoryName = categoryNames.getOrDefault(maxExpense.getCategoryId(), "未知分类");
            String remarkPart = StringUtils.hasText(maxExpense.getRemark())
                    ? "，备注：" + maxExpense.getRemark().trim()
                    : "";
            maxExpenseText = "%s 元（%s，分类：%s%s）".formatted(
                    LedgerMath.money(maxExpense.getAmount()).toPlainString(),
                    maxExpense.getRecordDate(),
                    categoryName,
                    remarkPart);
        }

        String monthOverMonth;
        if (previousOverview.getTotalExpense().signum() == 0) {
            monthOverMonth = "上月无支出记录，无法计算环比";
        } else {
            BigDecimal difference = overview.getTotalExpense().subtract(previousOverview.getTotalExpense());
            monthOverMonth = "上月支出 %s 元，本月%s %s 元（%s%%）".formatted(
                    previousOverview.getTotalExpense().toPlainString(),
                    difference.signum() >= 0 ? "增加" : "减少",
                    difference.abs().toPlainString(),
                    LedgerMath.percent(difference.abs(), previousOverview.getTotalExpense()).toPlainString());
        }

        String budgetText = Boolean.TRUE.equals(budget.getHasBudget())
                ? "预算 %s 元，已用 %s 元，剩余 %s 元，使用率 %s%%，预警等级 %s".formatted(
                budget.getBudgetAmount().toPlainString(), budget.getUsedAmount().toPlainString(),
                budget.getRemainingAmount().toPlainString(), budget.getUsageRate().toPlainString(),
                budget.getAlertLevel())
                : "本月未设置预算";

        return """
                请基于以下真实账单数据，为 %d 年 %d 月生成一份中文 Markdown《月度消费诊断报告》。
                禁止编造或修改任何数字，所有金额保留两位小数。

                ## 真实数据
                - 本月生活费额度：%s 元
                - 总支出：%s 元，共 %d 笔
                - 剩余生活费：%s 元
                - 预算情况：%s
                - 零消费天数（截至今天）：%d 天
                - 单笔最高消费：%s
                - 支出分类 Top 5：
                %s
                - 环比：%s

                ## 输出要求
                直接输出 Markdown（不要用代码块包裹），包含以下小节：
                1. 整体健康度评估
                2. 消费结构分析（结合 Top 5 分类与单笔最高消费）
                3. 预算执行情况
                4. 与上月环比
                5. 3-5 条具体可执行的省钱建议
                语气客观、有针对性，不要泛泛而谈。
                """.formatted(month.getYear(), month.getMonthValue(),
                overview.getBudgetAmount().toPlainString(),
                overview.getTotalExpense().toPlainString(), overview.getExpenseCount(),
                overview.getRemainingBudget().toPlainString(),
                budgetText, zeroExpenseDays, maxExpenseText,
                topCategories, monthOverMonth);
    }
}
