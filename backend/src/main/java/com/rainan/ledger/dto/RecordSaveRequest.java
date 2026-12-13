package com.rainan.ledger.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class RecordSaveRequest {

    @NotNull(message = "分类不能为空")
    private Long categoryId;

    @NotNull(message = "金额不能为空")
    @DecimalMin(value = "0.01", message = "金额必须大于 0")
    @Digits(integer = 8, fraction = 2, message = "金额最多 8 位整数、2 位小数")
    private BigDecimal amount;

    @NotNull(message = "记账日期不能为空")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate recordDate;

    @Size(max = 200, message = "备注最长 200 个字符")
    private String remark;

    @jakarta.validation.constraints.Pattern(
            regexp = "^(刚需|社交|犒劳|冲动)?$",
            message = "消费标签仅支持：刚需、社交、犒劳、冲动"
    )
    private String moodTag;

    @Size(max = 255, message = "消费凭证路径过长")
    private String receiptPath;
}
