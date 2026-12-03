package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;

@Data
@AllArgsConstructor
public class MonthlyOverviewVO {

    private String month;
    private Boolean hasBudget;
    private BigDecimal budgetAmount;
    private BigDecimal totalExpense;
    private BigDecimal remainingBudget;
    private Long expenseCount;
    private Integer zeroExpenseDays;
}
