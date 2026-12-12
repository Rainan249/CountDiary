package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.entity.BizBudget;
import com.rainan.ledger.entity.BizCategory;
import com.rainan.ledger.entity.BizRecord;
import com.rainan.ledger.mapper.BizBudgetMapper;
import com.rainan.ledger.mapper.BizCategoryMapper;
import com.rainan.ledger.mapper.BizRecordMapper;
import com.rainan.ledger.vo.CategoryRankingVO;
import com.rainan.ledger.vo.DailyAmountVO;
import com.rainan.ledger.vo.HeatmapVO;
import com.rainan.ledger.vo.MonthlyComparisonVO;
import com.rainan.ledger.vo.MonthlyInsightsVO;
import com.rainan.ledger.vo.MonthlyOverviewVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 所有聚合均在 Java 层用 BigDecimal 完成，SQL 仅做 user_id / record_date / type 过滤，
 * 不使用 SUM() 或任何 MySQL 专属日期函数，保证 SQLite 与 MySQL 行为一致。
 */
@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final BizRecordMapper recordMapper;
    private final BizCategoryMapper categoryMapper;
    private final BizBudgetMapper budgetMapper;

    public MonthlyOverviewVO overview(String month) {
        YearMonth targetMonth = LedgerMath.parseMonth(month);
        Long userId = UserContext.requireCurrentUserId();
        List<BizRecord> records = selectRecords(targetMonth.atDay(1), targetMonth.atEndOfMonth(), 1);

        BigDecimal totalExpense = LedgerMath.zero();
        for (BizRecord record : records) {
            totalExpense = totalExpense.add(LedgerMath.money(record.getAmount()));
        }

        BizBudget budget = budgetMapper.selectOne(Wrappers.<BizBudget>lambdaQuery()
                .eq(BizBudget::getUserId, userId)
                .eq(BizBudget::getTargetMonth, targetMonth.toString()));
        boolean hasBudget = budget != null;
        BigDecimal budgetAmount = hasBudget ? LedgerMath.money(budget.getAmount()) : LedgerMath.zero();
        BigDecimal remainingBudget = hasBudget ? budgetAmount.subtract(totalExpense) : LedgerMath.zero();

        return new MonthlyOverviewVO(targetMonth.toString(), hasBudget, budgetAmount, totalExpense,
                remainingBudget, (long) records.size(), zeroExpenseDays(targetMonth, records));
    }

    public List<CategoryRankingVO> categoryRanking(LocalDate startDate, LocalDate endDate) {
        if (startDate.isAfter(endDate)) {
            throw new BusinessException(400, "开始日期不能晚于结束日期");
        }
        List<BizRecord> records = selectRecords(startDate, endDate, 1);

        BigDecimal totalExpense = LedgerMath.zero();
        Map<Long, BigDecimal> amountByCategory = new HashMap<>();
        Map<Long, Long> countByCategory = new HashMap<>();
        for (BizRecord record : records) {
            BigDecimal amount = LedgerMath.money(record.getAmount());
            totalExpense = totalExpense.add(amount);
            amountByCategory.merge(record.getCategoryId(), amount, BigDecimal::add);
            countByCategory.merge(record.getCategoryId(), 1L, Long::sum);
        }
        if (amountByCategory.isEmpty()) {
            return List.of();
        }

        BigDecimal budgetAmount = singleMonthBudgetAmount(startDate, endDate);
        Map<Long, BizCategory> categories = categoryMapper.selectBatchIds(amountByCategory.keySet()).stream()
                .collect(Collectors.toMap(BizCategory::getId, Function.identity()));

        List<CategoryRankingVO> ranking = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> entry : amountByCategory.entrySet()) {
            Long categoryId = entry.getKey();
            BigDecimal categoryAmount = entry.getValue();
            BizCategory category = categories.get(categoryId);
            Long count = countByCategory.getOrDefault(categoryId, 0L);
            BigDecimal budgetRatio = budgetAmount == null ? null : LedgerMath.percent(categoryAmount, budgetAmount);
            ranking.add(new CategoryRankingVO(
                    categoryId,
                    category != null ? category.getName() : "",
                    category != null ? category.getIcon() : "",
                    category != null ? category.getColor() : "",
                    categoryAmount,
                    count,
                    LedgerMath.percent(categoryAmount, totalExpense),
                    budgetRatio));
        }
        ranking.sort(Comparator.comparing(CategoryRankingVO::getTotalAmount).reversed()
                .thenComparing(CategoryRankingVO::getCategoryId));
        return ranking;
    }

    public HeatmapVO heatmap(String month) {
        YearMonth targetMonth = LedgerMath.parseMonth(month);
        List<DailyAmountVO> dailyList = dailyAmounts(targetMonth);

        LocalDate today = LocalDate.now();
        YearMonth currentMonth = YearMonth.from(today);
        LocalDate countUntil = null;
        if (targetMonth.equals(currentMonth)) {
            countUntil = today;
        } else if (targetMonth.isBefore(currentMonth)) {
            countUntil = targetMonth.atEndOfMonth();
        }

        int zeroExpenseDays = 0;
        if (countUntil != null) {
            for (DailyAmountVO daily : dailyList) {
                if (!daily.getDate().isAfter(countUntil) && daily.getAmount().signum() == 0) {
                    zeroExpenseDays++;
                }
            }
        }
        return new HeatmapVO(targetMonth.toString(), zeroExpenseDays, dailyList);
    }

    public List<DailyAmountVO> dailyTrend(String month) {
        return dailyAmounts(LedgerMath.parseMonth(month));
    }

    public List<MonthlyComparisonVO> monthlyComparison(Integer months) {
        int count = months == null ? 6 : months;
        if (count < 3 || count > 12) {
            throw new BusinessException(400, "months 取值范围为 3-12");
        }

        YearMonth endMonth = YearMonth.from(LocalDate.now());
        YearMonth startMonth = endMonth.minusMonths(count - 1L);
        List<BizRecord> records = selectRecords(startMonth.atDay(1), endMonth.atEndOfMonth(), 1);

        Map<YearMonth, BigDecimal> expenseByMonth = new HashMap<>();
        for (BizRecord record : records) {
            expenseByMonth.merge(YearMonth.from(record.getRecordDate()), LedgerMath.money(record.getAmount()),
                    BigDecimal::add);
        }

        List<String> monthKeys = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            monthKeys.add(startMonth.plusMonths(index).toString());
        }
        Map<String, BigDecimal> budgetByMonth = new HashMap<>();
        List<BizBudget> budgets = budgetMapper.selectList(Wrappers.<BizBudget>lambdaQuery()
                .eq(BizBudget::getUserId, UserContext.requireCurrentUserId())
                .in(BizBudget::getTargetMonth, monthKeys));
        for (BizBudget budget : budgets) {
            budgetByMonth.put(budget.getTargetMonth(), LedgerMath.money(budget.getAmount()));
        }

        List<MonthlyComparisonVO> comparison = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            YearMonth month = startMonth.plusMonths(index);
            comparison.add(new MonthlyComparisonVO(
                    month.toString(),
                    budgetByMonth.getOrDefault(month.toString(), LedgerMath.zero()),
                    expenseByMonth.getOrDefault(month, LedgerMath.zero())));
        }
        return comparison;
    }

    private int zeroExpenseDays(YearMonth targetMonth, List<BizRecord> expenseRecords) {
        LocalDate today = LocalDate.now();
        YearMonth currentMonth = YearMonth.from(today);
        LocalDate countUntil;
        if (targetMonth.equals(currentMonth)) {
            countUntil = today;
        } else if (targetMonth.isBefore(currentMonth)) {
            countUntil = targetMonth.atEndOfMonth();
        } else {
            return 0;
        }

        Set<LocalDate> expenseDates = expenseRecords.stream()
                .map(BizRecord::getRecordDate)
                .collect(Collectors.toSet());
        int zeroDays = 0;
        for (int day = 1; day <= countUntil.getDayOfMonth(); day++) {
            if (!expenseDates.contains(targetMonth.atDay(day))) {
                zeroDays++;
            }
        }
        return zeroDays;
    }

    private List<DailyAmountVO> dailyAmounts(YearMonth targetMonth) {
        List<BizRecord> records = selectRecords(targetMonth.atDay(1), targetMonth.atEndOfMonth(), 1);
        Map<LocalDate, BigDecimal> amountByDate = new HashMap<>();
        for (BizRecord record : records) {
            amountByDate.merge(record.getRecordDate(), LedgerMath.money(record.getAmount()), BigDecimal::add);
        }

        List<DailyAmountVO> dailyList = new ArrayList<>(targetMonth.lengthOfMonth());
        for (int day = 1; day <= targetMonth.lengthOfMonth(); day++) {
            LocalDate date = targetMonth.atDay(day);
            dailyList.add(new DailyAmountVO(date, amountByDate.getOrDefault(date, LedgerMath.zero())));
        }
        return dailyList;
    }

    /**
     * 查询区间落在同一自然月且该月已有预算时，返回该月预算金额；否则返回 null。
     */
    private BigDecimal singleMonthBudgetAmount(LocalDate startDate, LocalDate endDate) {
        YearMonth startMonth = YearMonth.from(startDate);
        if (!startMonth.equals(YearMonth.from(endDate))) {
            return null;
        }
        BizBudget budget = budgetMapper.selectOne(Wrappers.<BizBudget>lambdaQuery()
                .eq(BizBudget::getUserId, UserContext.requireCurrentUserId())
                .eq(BizBudget::getTargetMonth, startMonth.toString()));
        if (budget == null || budget.getAmount() == null || budget.getAmount().signum() <= 0) {
            return null;
        }
        return LedgerMath.money(budget.getAmount());
    }

    public MonthlyInsightsVO insights(String month) {
        YearMonth targetMonth = LedgerMath.parseMonth(month);
        Long userId = UserContext.requireCurrentUserId();
        LocalDate start = targetMonth.atDay(1);
        LocalDate end = targetMonth.atEndOfMonth();
        List<BizRecord> records = selectRecords(start, end, 1);

        BigDecimal totalExpense = LedgerMath.zero();
        int latteCount = 0;
        BigDecimal latteAmount = LedgerMath.zero();
        int impulseCount = 0;
        BigDecimal impulseAmount = LedgerMath.zero();
        BigDecimal latteLimit = new BigDecimal("20.00");

        Map<Long, BigDecimal> curByCat = new HashMap<>();
        for (BizRecord record : records) {
            BigDecimal amt = LedgerMath.money(record.getAmount());
            totalExpense = totalExpense.add(amt);
            curByCat.merge(record.getCategoryId(), amt, BigDecimal::add);

            if (amt.compareTo(BigDecimal.ZERO) > 0 && amt.compareTo(latteLimit) <= 0) {
                latteCount++;
                latteAmount = latteAmount.add(amt);
            }
            if ("冲动".equals(record.getMoodTag())) {
                impulseCount++;
                impulseAmount = impulseAmount.add(amt);
            }
        }

        BizBudget budget = budgetMapper.selectOne(Wrappers.<BizBudget>lambdaQuery()
                .eq(BizBudget::getUserId, userId)
                .eq(BizBudget::getTargetMonth, targetMonth.toString()));
        boolean hasBudget = budget != null && budget.getAmount() != null && budget.getAmount().signum() > 0;
        BigDecimal budgetAmount = hasBudget ? LedgerMath.money(budget.getAmount()) : LedgerMath.zero();
        BigDecimal remainingBudget = hasBudget ? budgetAmount.subtract(totalExpense) : LedgerMath.zero();

        LocalDate today = LocalDate.now();
        YearMonth nowMonth = YearMonth.from(today);
        int remainingDays;
        LocalDate anchorEnd;
        if (targetMonth.isBefore(nowMonth)) {
            remainingDays = 0;
            anchorEnd = end;
        } else if (targetMonth.equals(nowMonth)) {
            remainingDays = (int) ChronoUnit.DAYS.between(today, end) + 1;
            anchorEnd = today;
        } else {
            remainingDays = targetMonth.lengthOfMonth();
            anchorEnd = start;
        }

        BigDecimal dailyAllowance = LedgerMath.zero();
        if (hasBudget && remainingDays > 0 && remainingBudget.signum() > 0) {
            dailyAllowance = remainingBudget.divide(BigDecimal.valueOf(remainingDays), 2, RoundingMode.HALF_UP);
        }

        LocalDate winStart = anchorEnd.minusDays(6);
        if (winStart.isBefore(start)) {
            winStart = start;
        }
        BigDecimal winSum = LedgerMath.zero();
        for (BizRecord record : records) {
            LocalDate d = record.getRecordDate();
            if (!d.isBefore(winStart) && !d.isAfter(anchorEnd)) {
                winSum = winSum.add(LedgerMath.money(record.getAmount()));
            }
        }
        int winDays = Math.max(1, (int) ChronoUnit.DAYS.between(winStart, anchorEnd) + 1);
        BigDecimal recent7dDailyAvg = winSum.divide(BigDecimal.valueOf(winDays), 2, RoundingMode.HALF_UP);

        int remainingAfterToday = targetMonth.equals(nowMonth)
                ? Math.max(0, remainingDays - 1)
                : remainingDays;
        BigDecimal projectedMonthExpense = LedgerMath.money(
                totalExpense.add(recent7dDailyAvg.multiply(BigDecimal.valueOf(remainingAfterToday))));
        BigDecimal projectedBalance = hasBudget
                ? LedgerMath.money(budgetAmount.subtract(projectedMonthExpense))
                : null;

        BigDecimal latteRatio = totalExpense.signum() > 0
                ? latteAmount.multiply(BigDecimal.valueOf(100)).divide(totalExpense, 1, RoundingMode.HALF_UP)
                : LedgerMath.zero();
        BigDecimal impulseRatio = totalExpense.signum() > 0
                ? impulseAmount.multiply(BigDecimal.valueOf(100)).divide(totalExpense, 1, RoundingMode.HALF_UP)
                : LedgerMath.zero();

        List<String> highlights = buildHighlights(
                targetMonth, records, curByCat, latteCount, latteAmount,
                hasBudget, projectedBalance, zeroExpenseDays(targetMonth, records));

        return new MonthlyInsightsVO(
                targetMonth.toString(),
                hasBudget,
                remainingDays,
                dailyAllowance,
                recent7dDailyAvg,
                projectedMonthExpense,
                projectedBalance,
                latteCount,
                LedgerMath.money(latteAmount),
                latteRatio,
                impulseCount,
                LedgerMath.money(impulseAmount),
                impulseRatio,
                highlights);
    }

    private List<String> buildHighlights(
            YearMonth targetMonth,
            List<BizRecord> records,
            Map<Long, BigDecimal> curByCat,
            int latteCount,
            BigDecimal latteAmount,
            boolean hasBudget,
            BigDecimal projectedBalance,
            int zeroDays) {
        List<String> list = new ArrayList<>();

        YearMonth prevMonth = targetMonth.minusMonths(1);
        List<BizRecord> prevRecords = selectRecords(prevMonth.atDay(1), prevMonth.atEndOfMonth(), 1);
        if (!curByCat.isEmpty() && !prevRecords.isEmpty()) {
            Map<Long, BigDecimal> prevByCat = new HashMap<>();
            for (BizRecord r : prevRecords) {
                prevByCat.merge(r.getCategoryId(), LedgerMath.money(r.getAmount()), BigDecimal::add);
            }
            Long topJumpCatId = null;
            BigDecimal topJumpDelta = BigDecimal.ZERO;
            for (Map.Entry<Long, BigDecimal> entry : curByCat.entrySet()) {
                BigDecimal prevVal = prevByCat.getOrDefault(entry.getKey(), LedgerMath.zero());
                BigDecimal delta = entry.getValue().subtract(prevVal);
                if (delta.compareTo(topJumpDelta) > 0) {
                    topJumpDelta = delta;
                    topJumpCatId = entry.getKey();
                }
            }
            if (topJumpCatId != null && topJumpDelta.compareTo(new BigDecimal("20.00")) >= 0) {
                BizCategory cat = categoryMapper.selectById(topJumpCatId);
                String catName = cat != null ? cat.getName() : "消费";
                list.add("本月「" + catName + "」比上月同期多花 ¥" + LedgerMath.money(topJumpDelta));
            }
        }

        if (latteCount >= 3) {
            list.add("20 元以下小额高频消费共 " + latteCount + " 笔，累计 ¥" + LedgerMath.money(latteAmount));
        }

        if (hasBudget && projectedBalance != null) {
            if (projectedBalance.signum() >= 0) {
                list.add("按近 7 日消费节奏，月底预计可结余 ¥" + projectedBalance);
            } else {
                list.add("按近 7 日消费节奏，月底预计将超支 ¥" + projectedBalance.abs());
            }
        } else if (zeroDays > 0 && !records.isEmpty()) {
            list.add("本月已实现 " + zeroDays + " 天零消费，继续保持克制");
        }

        if (list.isEmpty()) {
            list.add(records.isEmpty()
                    ? "本月还没有消费记录，试试用上方一句话极速记一笔"
                    : "本月共记账 " + records.size() + " 笔，消费节奏平稳");
        }
        return list;
    }

    private List<BizRecord> selectRecords(LocalDate startDate, LocalDate endDate, Integer type) {
        LambdaQueryWrapper<BizRecord> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(BizRecord::getUserId, UserContext.requireCurrentUserId())
                .ge(BizRecord::getRecordDate, startDate)
                .le(BizRecord::getRecordDate, endDate);
        if (type != null) {
            wrapper.eq(BizRecord::getType, type);
        }
        return recordMapper.selectList(wrapper);
    }
}
