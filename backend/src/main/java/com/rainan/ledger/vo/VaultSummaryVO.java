package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
@AllArgsConstructor
public class VaultSummaryVO {

    private BigDecimal totalBalance;
    private BigDecimal goalAmount;
    private BigDecimal progressRate;
    private String lastMonth;
    private BigDecimal lastMonthSurplus;
    private List<VaultGoalVO> goals;
    private List<VaultRecordVO> records;
}
