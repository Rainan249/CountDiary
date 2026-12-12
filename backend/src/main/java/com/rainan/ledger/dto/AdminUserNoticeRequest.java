package com.rainan.ledger.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AdminUserNoticeRequest {

    @NotBlank(message = "通知内容不能为空")
    @Size(max = 500, message = "通知内容最多 500 个字符")
    private String content;
}
