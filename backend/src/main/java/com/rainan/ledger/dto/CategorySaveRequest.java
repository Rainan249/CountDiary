package com.rainan.ledger.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CategorySaveRequest {

    @NotBlank(message = "分类名称不能为空")
    @Size(max = 20, message = "分类名称最长 20 个字符")
    private String name;

    @NotNull(message = "收支类型不能为空")
    @Min(value = 1, message = "收支类型仅支持 1（支出）或 2（收入）")
    @Max(value = 2, message = "收支类型仅支持 1（支出）或 2（收入）")
    private Integer type;

    @NotBlank(message = "分类图标不能为空")
    @Pattern(regexp = "^[A-Za-z0-9_-]{1,50}$", message = "图标标识格式不合法")
    private String icon;

    @NotBlank(message = "分类色值不能为空")
    @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "颜色需为 #RRGGBB 六位十六进制格式")
    private String color;

    @Min(value = 0, message = "排序值不能小于 0")
    @Max(value = 9999, message = "排序值不能大于 9999")
    private Integer sortOrder;
}
