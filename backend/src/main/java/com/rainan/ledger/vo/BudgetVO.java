package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;

@Data
@AllArgsConstructor
public class BudgetVO {

    private Boolean hasBudget;
    private String targetMonth;
    private BigDecimal budgetAmount;
    private BigDecimal usedAmount;
    private BigDecimal remainingAmount;
    private BigDecimal dailyAvailable;
    private BigDecimal usageRate;
    private String alertLevel;
}
