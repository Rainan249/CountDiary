package com.rainan.ledger.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AdminDefaultAiConfigSaveRequest {

    @NotNull(message = "请指定是否启用默认 AI")
    private Boolean enabled;

    @Size(max = 255, message = "接口地址最长 255 个字符")
    private String baseUrl;

    @Size(max = 255, message = "API Key 最长 255 个字符")
    private String apiKey;

    @Size(max = 100, message = "模型名称最长 100 个字符")
    private String modelName;
}
