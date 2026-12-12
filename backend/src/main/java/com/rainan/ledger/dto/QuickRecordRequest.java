package com.rainan.ledger.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class QuickRecordRequest {

    @NotBlank(message = "请输入记账描述")
    @Size(max = 200, message = "描述最多 200 个字符")
    private String text;
}
