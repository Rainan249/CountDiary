package com.rainan.ledger.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AiConfigSaveRequest {

    @NotBlank(message = "接口地址不能为空")
    @Size(max = 255, message = "接口地址最长 255 个字符")
    private String baseUrl;

    @NotBlank(message = "API Key 不能为空")
    @Size(max = 255, message = "API Key 最长 255 个字符")
    private String apiKey;

    @NotBlank(message = "模型名称不能为空")
    @Size(max = 100, message = "模型名称最长 100 个字符")
    private String modelName;
}
