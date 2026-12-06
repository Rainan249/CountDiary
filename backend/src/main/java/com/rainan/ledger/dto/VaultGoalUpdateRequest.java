package com.rainan.ledger.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class VaultGoalUpdateRequest {

    @Size(max = 32, message = "目标名称最长 32 个字符")
    private String name;

    @DecimalMin(value = "0.01", message = "目标金额必须大于 0")
    @Digits(integer = 8, fraction = 2, message = "金额最多 8 位整数、2 位小数")
    private BigDecimal targetAmount;

    @Size(max = 50, message = "图标标识最长 50 个字符")
    private String icon;

    @Size(max = 16, message = "颜色值最长 16 个字符")
    private String color;

    @Min(value = 1, message = "目标状态仅支持 1（进行中）或 2（已归档）")
    @Max(value = 2, message = "目标状态仅支持 1（进行中）或 2（已归档）")
    private Integer status;
}
