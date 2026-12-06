package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;

@Data
@AllArgsConstructor
public class VaultGoalVO {

    private Long id;
    private String name;
    private BigDecimal targetAmount;
    /**
     * 该目标下存入金额合计 - 取出金额合计
     */
    private BigDecimal balance;
    /**
     * balance / targetAmount * 100，保留 2 位小数，可超过 100
     */
    private BigDecimal progressRate;
    /**
     * 距离目标还差多少，已达成时为 0.00
     */
    private BigDecimal remaining;
    private Long recordCount;
    private String icon;
    private String color;
    /**
     * 1-进行中，2-已归档
     */
    private Integer status;
}
