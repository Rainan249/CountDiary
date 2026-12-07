package com.rainan.ledger.service;

import com.rainan.ledger.dto.VaultGoalUpdateRequest;
import com.rainan.ledger.support.ServiceTestSupport;
import com.rainan.ledger.vo.VaultTransferVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class VaultServiceTest extends ServiceTestSupport {

    @Test
    @DisplayName("取出金额超过目标余额时返回 400，余额保持不变")
    void withdrawMoreThanGoalBalanceIsRejected() {
        Long userId = newUser();
        Long goalId = ensureGoal(userId);
        deposit(goalId, "100.00");

        expectError(400, () -> withdraw(goalId, "100.01"));
        assertMoney("100.00", vaultService.balanceOf(userId, goalId));
    }

    @Test
    @DisplayName("归档目标禁止存入但允许取出")
    void archivedGoalOnlyAllowsWithdraw() {
        Long userId = newUser();
        Long goalId = ensureGoal(userId);
        deposit(goalId, "50.00");

        VaultGoalUpdateRequest archive = new VaultGoalUpdateRequest();
        archive.setStatus(2);
        vaultService.updateGoal(goalId, archive);

        expectError(400, () -> deposit(goalId, "10.00"));
        withdraw(goalId, "10.00");
        assertMoney("40.00", vaultService.balanceOf(userId, goalId));
    }

    @Test
    @DisplayName("上月结余只能转入小金库一次")
    void transferSurplusOncePerMonth() {
        Long userId = newUser();
        YearMonth lastMonth = YearMonth.now().minusMonths(1);
        saveBudget(lastMonth, "100.00");
        insertExpense(userId, 1L, "30.00", lastMonth.atDay(15), "上月食堂");

        VaultTransferVO transfer = vaultService.transferSurplus(lastMonth.toString(), null);
        assertEquals(lastMonth.toString(), transfer.getMonth());
        assertMoney("70.00", transfer.getAmount());

        expectError(400, () -> vaultService.transferSurplus(lastMonth.toString(), null));
    }

    @Test
    @DisplayName("已有流水的目标不能删除")
    void goalWithRecordsCannotBeDeleted() {
        Long userId = newUser();
        Long goalId = ensureGoal(userId);
        deposit(goalId, "10.00");

        expectError(400, () -> vaultService.deleteGoal(goalId));
        assertNotNull(goalMapper.selectById(goalId));
    }

    @Test
    @DisplayName("向其他用户的心愿目标存入返回 403")
    void depositIntoAnotherUsersGoalIsForbidden() {
        Long ownerId = newUser();
        Long goalId = ensureGoal(ownerId);

        newUser();
        expectError(403, () -> vaultService.create(
                vaultRequest(goalId, 1, "红包回血", "10.00", LocalDate.now())));

        assertMoney("0.00", vaultService.balanceOf(ownerId, goalId));
    }
}
