package com.rainan.ledger.service;

import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.support.ServiceTestSupport;
import com.rainan.ledger.vo.BudgetVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BudgetServiceTest extends ServiceTestSupport {

    @Test
    @DisplayName("预算 100 的四档预警边界")
    void alertLevelBoundaries() {
        checkAlert("79.99", "NORMAL");
        checkAlert("80.00", "WARNING");
        checkAlert("100.00", "WARNING");
        checkAlert("100.01", "EXCEEDED");
    }

    private void checkAlert(String usedAmount, String expectedLevel) {
        Long userId = newUser();
        YearMonth current = YearMonth.now();
        saveBudget(current, "100.00");
        insertExpense(userId, 1L, usedAmount, LocalDate.now(), "本月支出");

        BudgetVO overview = budgetService.getOverview(current.toString());

        assertTrue(overview.getHasBudget());
        assertMoney("100.00", overview.getBudgetAmount());
        assertMoney(usedAmount, overview.getUsedAmount());
        assertEquals(expectedLevel, overview.getAlertLevel());
    }

    @Test
    @DisplayName("当月日均可用额度按剩余天数（含今天）均分剩余预算")
    void dailyAvailableForCurrentMonthSplitsRemainingBudget() {
        newUser();
        YearMonth current = YearMonth.now();
        saveBudget(current, "100.00");

        BudgetVO overview = budgetService.getOverview(current.toString());

        int remainingDays = current.lengthOfMonth() - LocalDate.now().getDayOfMonth() + 1;
        BigDecimal expected = LedgerMath.divide(new BigDecimal("100.00"), remainingDays);
        assertMoney(expected.toPlainString(), overview.getDailyAvailable());
    }

    @Test
    @DisplayName("历史月份的日均可用额度为 0")
    void dailyAvailableIsZeroForPastMonth() {
        newUser();
        YearMonth lastMonth = YearMonth.now().minusMonths(1);
        saveBudget(lastMonth, "100.00");

        BudgetVO overview = budgetService.getOverview(lastMonth.toString());

        assertMoney("0.00", overview.getDailyAvailable());
    }

    @Test
    @DisplayName("未来月份的日均可用额度按当月天数均分预算")
    void dailyAvailableForFutureMonthUsesCurrentMonthDays() {
        newUser();
        YearMonth current = YearMonth.now();
        YearMonth nextMonth = current.plusMonths(1);
        saveBudget(nextMonth, "100.00");

        BudgetVO overview = budgetService.getOverview(nextMonth.toString());

        BigDecimal expected = LedgerMath.divide(new BigDecimal("100.00"), current.lengthOfMonth());
        assertMoney(expected.toPlainString(), overview.getDailyAvailable());
    }

    @Test
    @DisplayName("未设置预算时 hasBudget=false 且预警等级为 NONE")
    void missingBudgetYieldsNoneAlert() {
        newUser();

        BudgetVO overview = budgetService.getOverview(YearMonth.now().toString());

        assertFalse(overview.getHasBudget());
        assertEquals("NONE", overview.getAlertLevel());
        assertMoney("0.00", overview.getBudgetAmount());
        assertMoney("0.00", overview.getUsedAmount());
        assertMoney("0.00", overview.getDailyAvailable());
    }
}
