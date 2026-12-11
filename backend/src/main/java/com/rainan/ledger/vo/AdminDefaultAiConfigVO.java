package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class AdminDefaultAiConfigVO {

    private Boolean enabled;
    private String baseUrl;
    private String apiKey;
    private Boolean hasApiKey;
    private String modelName;
}
