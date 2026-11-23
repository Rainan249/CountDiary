package com.rainan.ledger.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ChatRequest {

    @NotBlank(message = "conversationId 不能为空")
    @Size(max = 64, message = "conversationId 最长 64 个字符")
    private String conversationId;

    @NotBlank(message = "消息内容不能为空")
    @Size(max = 2000, message = "消息内容最长 2000 个字符")
    private String message;
}
