package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.rainan.ledger.common.AiUrlUtils;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.dto.AiConfigSaveRequest;
import com.rainan.ledger.dto.ModelListRequest;
import com.rainan.ledger.entity.BizAiConfig;
import com.rainan.ledger.mapper.BizAiConfigMapper;
import com.rainan.ledger.vo.AiConfigVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class AiConfigService {

    public static final String DEFAULT_BASE_URL = "https://api.deepseek.com/v1";
    public static final String DEFAULT_MODEL_NAME = "deepseek-chat";

    private final BizAiConfigMapper configMapper;
    private final RestClient restClient;

    public AiConfigService(BizAiConfigMapper configMapper) {
        this.configMapper = configMapper;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(10_000);
        requestFactory.setReadTimeout(30_000);
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    public AiConfigVO getConfig() {
        BizAiConfig config = findConfig(UserContext.requireCurrentUserId());
        if (config == null) {
            return new AiConfigVO(DEFAULT_BASE_URL, "", false, DEFAULT_MODEL_NAME);
        }
        boolean hasApiKey = StringUtils.hasText(config.getApiKey());
        return new AiConfigVO(config.getBaseUrl(), hasApiKey ? mask(config.getApiKey()) : "",
                hasApiKey, config.getModelName());
    }

    public void save(AiConfigSaveRequest request) {
        Long userId = UserContext.requireCurrentUserId();
        BizAiConfig config = findConfig(userId);

        String apiKey = request.getApiKey().trim();
        if (apiKey.contains("****")) {
            if (config == null || !StringUtils.hasText(config.getApiKey())) {
                throw new BusinessException(400, "请填写有效的 API Key");
            }
            apiKey = config.getApiKey();
        }

        String baseUrl = AiUrlUtils.normalize(request.getBaseUrl());
        if (config == null) {
            config = new BizAiConfig();
            config.setUserId(userId);
            config.setBaseUrl(baseUrl);
            config.setApiKey(apiKey);
            config.setModelName(request.getModelName().trim());
            configMapper.insert(config);
        } else {
            config.setBaseUrl(baseUrl);
            config.setApiKey(apiKey);
            config.setModelName(request.getModelName().trim());
            configMapper.updateById(config);
        }
    }

    /**
     * 代理 {baseUrl}/models，解决浏览器直连第三方 API 的 CORS 问题。
     */
    public List<String> fetchModels(ModelListRequest request) {
        String baseUrl = AiUrlUtils.normalize(request.getBaseUrl());
        if (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://")) {
            throw new BusinessException(400, "接口地址需以 http:// 或 https:// 开头");
        }
        String apiKey = resolveApiKey(request.getApiKey());

        JsonNode body;
        try {
            body = restClient.get()
                    .uri(baseUrl + "/models")
                    .header("Authorization", "Bearer " + apiKey)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientException | IllegalArgumentException e) {
            log.warn("Fetch AI model list failed, baseUrl={}", baseUrl, e);
            throw new BusinessException(400, "获取模型列表失败，请检查接口地址或 API Key 是否正确");
        }

        if (body == null || !body.path("data").isArray()) {
            throw new BusinessException(400, "模型列表响应格式异常，请检查接口地址是否为 OpenAI 兼容接口");
        }
        List<String> modelIds = new ArrayList<>();
        for (JsonNode item : body.path("data")) {
            if (item.hasNonNull("id")) {
                modelIds.add(item.get("id").asText());
            }
        }
        modelIds.sort(String::compareTo);
        return modelIds;
    }

    private String resolveApiKey(String rawApiKey) {
        String apiKey = rawApiKey.trim();
        if (!apiKey.contains("****")) {
            return apiKey;
        }
        BizAiConfig config = findConfig(UserContext.requireCurrentUserId());
        if (config == null || !StringUtils.hasText(config.getApiKey())) {
            throw new BusinessException(400, "请先保存 API Key");
        }
        return config.getApiKey();
    }

    private BizAiConfig findConfig(Long userId) {
        return configMapper.selectOne(Wrappers.<BizAiConfig>lambdaQuery()
                .eq(BizAiConfig::getUserId, userId));
    }

    private String mask(String apiKey) {
        if (!StringUtils.hasText(apiKey)) {
            return "";
        }
        if (apiKey.length() <= 7) {
            return "****";
        }
        return apiKey.substring(0, 3) + "****" + apiKey.substring(apiKey.length() - 4);
    }
}
