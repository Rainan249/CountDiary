package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;

@Data
@AllArgsConstructor
public class BudgetSuggestionItemVO {

    private Long categoryId;
    private String categoryName;
    private String categoryIcon;
    private String color;
    /**
     * 历史月均支出，供前端对照建议值
     */
    private BigDecimal averageMonthlyAmount;
    private BigDecimal suggestedAmount;
    private String reason;
}
