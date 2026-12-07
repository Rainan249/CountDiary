package com.rainan.ledger.service;

import com.rainan.ledger.support.ServiceTestSupport;
import com.rainan.ledger.vo.HeatmapVO;
import com.rainan.ledger.vo.MonthlyOverviewVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AnalyticsServiceTest extends ServiceTestSupport {

    @Test
    @DisplayName("月度总览只统计目标月份的支出")
    void overviewSumsExpenseOfGivenMonthOnly() {
        Long userId = newUser();
        YearMonth current = YearMonth.now();
        YearMonth lastMonth = current.minusMonths(1);
        insertExpense(userId, 1L, "10.00", lastMonth.atDay(15), "上月支出");
        insertExpense(userId, 2L, "20.00", current.atDay(1), "本月支出");

        MonthlyOverviewVO last = analyticsService.overview(lastMonth.toString());
        assertEquals(lastMonth.toString(), last.getMonth());
        assertMoney("10.00", last.getTotalExpense());
        assertEquals(Long.valueOf(1L), last.getExpenseCount());

        MonthlyOverviewVO now = analyticsService.overview(current.toString());
        assertMoney("20.00", now.getTotalExpense());
        assertEquals(Long.valueOf(1L), now.getExpenseCount());
    }

    @Test
    @DisplayName("本月无账单时零消费天数等于今天几号")
    void zeroExpenseDaysOfCurrentMonthEqualsTodayDayOfMonth() {
        newUser();

        MonthlyOverviewVO overview = analyticsService.overview(YearMonth.now().toString());

        assertMoney("0.00", overview.getTotalExpense());
        assertEquals(Integer.valueOf(LocalDate.now().getDayOfMonth()), overview.getZeroExpenseDays());
    }

    @Test
    @DisplayName("未来月份的零消费天数为 0")
    void zeroExpenseDaysOfFutureMonthIsZero() {
        newUser();

        MonthlyOverviewVO overview = analyticsService.overview(YearMonth.now().plusMonths(1).toString());

        assertEquals(Integer.valueOf(0), overview.getZeroExpenseDays());
    }

    @Test
    @DisplayName("历史月份零消费天数 = 当月天数 - 有支出的天数")
    void zeroExpenseDaysOfPastMonthExcludesSpentDays() {
        Long userId = newUser();
        YearMonth lastMonth = YearMonth.now().minusMonths(1);
        insertExpense(userId, 1L, "5.00", lastMonth.atDay(1), "月初支出");

        MonthlyOverviewVO overview = analyticsService.overview(lastMonth.toString());

        assertEquals(Integer.valueOf(lastMonth.lengthOfMonth() - 1), overview.getZeroExpenseDays());
    }

    @Test
    @DisplayName("热力图覆盖目标月每一天")
    void heatmapListsEveryDayOfMonth() {
        newUser();
        YearMonth lastMonth = YearMonth.now().minusMonths(1);

        HeatmapVO heatmap = analyticsService.heatmap(lastMonth.toString());

        assertEquals(lastMonth.lengthOfMonth(), heatmap.getDailyList().size());
        assertEquals(lastMonth.atEndOfMonth(), heatmap.getDailyList().get(lastMonth.lengthOfMonth() - 1).getDate());
        assertEquals(Integer.valueOf(lastMonth.lengthOfMonth()), heatmap.getZeroExpenseDays());
    }
}
