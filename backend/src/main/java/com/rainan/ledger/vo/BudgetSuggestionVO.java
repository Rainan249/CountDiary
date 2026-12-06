package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
@AllArgsConstructor
public class BudgetSuggestionVO {

    private String targetMonth;
    private BigDecimal totalSuggested;
    /**
     * 参与统计的有账单自然月数量
     */
    private Integer historyMonths;
    private String summary;
    private List<BudgetSuggestionItemVO> categories;
}
