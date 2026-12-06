package com.rainan.ledger.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class VaultGoalCreateRequest {

    @NotBlank(message = "目标名称不能为空")
    @Size(max = 32, message = "目标名称最长 32 个字符")
    private String name;

    @NotNull(message = "目标金额不能为空")
    @DecimalMin(value = "0.01", message = "目标金额必须大于 0")
    @Digits(integer = 8, fraction = 2, message = "金额最多 8 位整数、2 位小数")
    private BigDecimal targetAmount;

    @Size(max = 50, message = "图标标识最长 50 个字符")
    private String icon;

    @Size(max = 16, message = "颜色值最长 16 个字符")
    private String color;
}
