package com.rainan.ledger.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class TemplateSaveRequest {

    @NotNull(message = "分类不能为空")
    private Long categoryId;

    @NotBlank(message = "固定支出名称不能为空")
    @Size(max = 50, message = "固定支出名称最长 50 个字符")
    private String title;

    @NotNull(message = "金额不能为空")
    @DecimalMin(value = "0.01", message = "金额必须大于 0")
    @Digits(integer = 8, fraction = 2, message = "金额最多 8 位整数、2 位小数")
    private BigDecimal amount;

    @NotNull(message = "扣款日不能为空")
    @Min(value = 1, message = "扣款日需在 1-31 之间")
    @Max(value = 31, message = "扣款日需在 1-31 之间")
    private Integer billingDay;

    @NotNull(message = "自动生成开关不能为空")
    @Min(value = 0, message = "autoGenerate 仅支持 0 或 1")
    @Max(value = 1, message = "autoGenerate 仅支持 0 或 1")
    private Integer autoGenerate;

    @Size(max = 200, message = "备注最长 200 个字符")
    private String remark;
}
