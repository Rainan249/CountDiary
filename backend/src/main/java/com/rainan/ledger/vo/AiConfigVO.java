package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class AiConfigVO {

    private String baseUrl;
    private String apiKey;
    private Boolean hasApiKey;
    private String modelName;
    private Boolean usingDefault;
    private Boolean defaultAvailable;
    private String defaultModelName;

    public AiConfigVO(String baseUrl, String apiKey, Boolean hasApiKey, String modelName) {
        this(baseUrl, apiKey, hasApiKey, modelName, false, false, "");
    }
}
