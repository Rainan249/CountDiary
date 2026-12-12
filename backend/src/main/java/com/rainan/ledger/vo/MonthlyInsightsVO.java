package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
@AllArgsConstructor
public class MonthlyInsightsVO {

    private String month;
    private Boolean hasBudget;
    private Integer remainingDays;
    private BigDecimal dailyAllowance;
    private BigDecimal recent7dDailyAvg;
    private BigDecimal projectedMonthExpense;
    private BigDecimal projectedBalance;
    private Integer latteCount;
    private BigDecimal latteAmount;
    private BigDecimal latteRatio;
    private Integer impulseCount;
    private BigDecimal impulseAmount;
    private BigDecimal impulseRatio;
    private List<String> highlights;
}
