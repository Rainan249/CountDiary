package com.rainan.ledger.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class BudgetSuggestionRequest {

    @NotBlank(message = "目标月份不能为空")
    @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$", message = "目标月份格式应为 YYYY-MM")
    private String targetMonth;
}
