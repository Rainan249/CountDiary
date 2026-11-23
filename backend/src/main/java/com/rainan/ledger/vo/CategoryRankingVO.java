package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;

@Data
@AllArgsConstructor
public class CategoryRankingVO {

    private Long categoryId;
    private String categoryName;
    private String categoryIcon;
    private String color;
    private BigDecimal totalAmount;
    private Long count;
    private BigDecimal expenseRatio;
    private BigDecimal budgetRatio;
}
