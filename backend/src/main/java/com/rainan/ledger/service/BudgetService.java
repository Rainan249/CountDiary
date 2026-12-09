package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.dto.BudgetSaveRequest;
import com.rainan.ledger.entity.BizBudget;
import com.rainan.ledger.entity.BizRecord;
import com.rainan.ledger.mapper.BizBudgetMapper;
import com.rainan.ledger.mapper.BizRecordMapper;
import com.rainan.ledger.vo.BudgetVO;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BudgetService {

    private static final BigDecimal WARNING_RATE = BigDecimal.valueOf(80);
    private static final BigDecimal EXCEEDED_RATE = BigDecimal.valueOf(100);

    private final BizBudgetMapper budgetMapper;
    private final BizRecordMapper recordMapper;

    public BudgetVO getOverview(String month) {
        return getOverview(UserContext.requireCurrentUserId(), month);
    }

    /**
     * 供 AI Tool 等无 ThreadLocal 上下文的调用方按 userId 读取。
     */
    public BudgetVO getOverview(Long userId, String month) {
        YearMonth targetMonth = LedgerMath.parseMonth(month);
        BigDecimal usedAmount = sumExpense(userId, targetMonth);

        BizBudget budget = budgetMapper.selectOne(Wrappers.<BizBudget>lambdaQuery()
                .eq(BizBudget::getUserId, userId)
                .eq(BizBudget::getTargetMonth, targetMonth.toString()));
        if (budget == null) {
            return new BudgetVO(false, targetMonth.toString(), LedgerMath.zero(), usedAmount,
                    LedgerMath.zero(), LedgerMath.zero(), LedgerMath.zero(), "NONE");
        }

        BigDecimal budgetAmount = LedgerMath.money(budget.getAmount());
        BigDecimal remainingAmount = budgetAmount.subtract(usedAmount);
        BigDecimal usageRate = LedgerMath.percent(usedAmount, budgetAmount);
        return new BudgetVO(true, targetMonth.toString(), budgetAmount, usedAmount,
                remainingAmount, dailyAvailable(targetMonth, budgetAmount, remainingAmount),
                usageRate, alertLevel(usedAmount, budgetAmount, usageRate));
    }

    @Transactional
    public void save(BudgetSaveRequest request) {
        YearMonth targetMonth = LedgerMath.parseMonth(request.getTargetMonth());
        Long userId = UserContext.requireCurrentUserId();
        BigDecimal amount = LedgerMath.money(request.getAmount());

        BizBudget budget = budgetMapper.selectOne(Wrappers.<BizBudget>lambdaQuery()
                .eq(BizBudget::getUserId, userId)
                .eq(BizBudget::getTargetMonth, targetMonth.toString()));
        if (budget == null) {
            budget = new BizBudget();
            budget.setUserId(userId);
            budget.setTargetMonth(targetMonth.toString());
            budget.setAmount(amount);
            try {
                budgetMapper.insert(budget);
            } catch (DataIntegrityViolationException e) {
                BizBudget existing = budgetMapper.selectOne(Wrappers.<BizBudget>lambdaQuery()
                        .eq(BizBudget::getUserId, userId)
                        .eq(BizBudget::getTargetMonth, targetMonth.toString()));
                if (existing == null) {
                    throw e;
                }
                existing.setAmount(amount);
                budgetMapper.updateById(existing);
            }
        } else {
            budget.setAmount(amount);
            budgetMapper.updateById(budget);
        }
    }

    private BigDecimal sumExpense(Long userId, YearMonth month) {
        List<BizRecord> records = recordMapper.selectList(Wrappers.<BizRecord>lambdaQuery()
                .eq(BizRecord::getUserId, userId)
                .eq(BizRecord::getType, 1)
                .ge(BizRecord::getRecordDate, month.atDay(1))
                .le(BizRecord::getRecordDate, month.atEndOfMonth()));
        BigDecimal total = LedgerMath.zero();
        for (BizRecord record : records) {
            total = total.add(LedgerMath.money(record.getAmount()));
        }
        return total;
    }

    private BigDecimal dailyAvailable(YearMonth targetMonth, BigDecimal budgetAmount, BigDecimal remainingAmount) {
        LocalDate today = LocalDate.now();
        YearMonth currentMonth = YearMonth.from(today);
        if (targetMonth.equals(currentMonth)) {
            int remainingDays = targetMonth.lengthOfMonth() - today.getDayOfMonth() + 1;
            BigDecimal positiveRemaining = remainingAmount.max(LedgerMath.zero());
            return LedgerMath.divide(positiveRemaining, remainingDays);
        }
        if (targetMonth.isAfter(currentMonth)) {
            return LedgerMath.divide(budgetAmount, targetMonth.lengthOfMonth());
        }
        return LedgerMath.zero();
    }

    private String alertLevel(BigDecimal usedAmount, BigDecimal budgetAmount, BigDecimal usageRate) {
        if (budgetAmount.signum() > 0 && usedAmount.compareTo(budgetAmount) > 0) {
            return "EXCEEDED";
        }
        if (usageRate.compareTo(WARNING_RATE) < 0) {
            return "NORMAL";
        }
        if (usageRate.compareTo(EXCEEDED_RATE) <= 0) {
            return "WARNING";
        }
        return "EXCEEDED";
    }
}
