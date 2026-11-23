package com.rainan.ledger.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class BudgetSaveRequest {

    @NotBlank(message = "目标月份不能为空")
    @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$", message = "目标月份格式应为 YYYY-MM")
    private String targetMonth;

    @NotNull(message = "预算金额不能为空")
    @DecimalMin(value = "0.01", message = "预算金额必须大于 0")
    @Digits(integer = 8, fraction = 2, message = "预算金额最多 8 位整数、2 位小数")
    private BigDecimal amount;
}
