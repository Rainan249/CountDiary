package com.rainan.ledger.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class VaultGoalSaveRequest {

    @NotNull(message = "心愿目标金额不能为空")
    @DecimalMin(value = "0.01", message = "心愿目标金额必须大于 0")
    @Digits(integer = 8, fraction = 2, message = "金额最多 8 位整数、2 位小数")
    private BigDecimal goalAmount;
}
