package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;

@Data
@AllArgsConstructor
public class MonthlyComparisonVO {

    private String month;
    private BigDecimal expense;
    private BigDecimal income;
}
