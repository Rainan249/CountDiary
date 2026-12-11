package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.rainan.ledger.common.AiUrlUtils;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.dto.AdminDefaultAiConfigSaveRequest;
import com.rainan.ledger.dto.AiConfigSaveRequest;
import com.rainan.ledger.dto.ModelListRequest;
import com.rainan.ledger.entity.BizAiConfig;
import com.rainan.ledger.entity.SysAiDefaultConfig;
import com.rainan.ledger.mapper.BizAiConfigMapper;
import com.rainan.ledger.mapper.SysAiDefaultConfigMapper;
import com.rainan.ledger.vo.AdminDefaultAiConfigVO;
import com.rainan.ledger.vo.AiConfigVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

@Slf4j
@Service
public class AiConfigService {

    public static final String DEFAULT_BASE_URL = "https://api.deepseek.com/v1";
    public static final String DEFAULT_MODEL_NAME = "deepseek-chat";
    public static final String SYSTEM_DEFAULT_MODEL_LABEL = "系统默认";

    private static final String ENC_PREFIX = "enc:v1:";
    private static final String AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_BIT_LENGTH = 128;

    private final BizAiConfigMapper configMapper;
    private final SysAiDefaultConfigMapper defaultConfigMapper;
    private final RestClient restClient;
    private final boolean allowPrivateUrl;
    private final SecretKeySpec secretKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public record EffectiveAiConfig(String baseUrl, String plainApiKey, String modelName) {
    }

    @Autowired
    public AiConfigService(
            BizAiConfigMapper configMapper,
            SysAiDefaultConfigMapper defaultConfigMapper,
            @Value("${ledger.ai.allow-private-url:false}") boolean allowPrivateUrl,
            @Value("${ledger.ai.encryption-secret:${jwt.secret}}") String encryptionSecret) {
        this.configMapper = configMapper;
        this.defaultConfigMapper = defaultConfigMapper;
        this.allowPrivateUrl = allowPrivateUrl;
        this.secretKey = deriveKey(encryptionSecret);
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory() {
            @Override
            protected void prepareConnection(HttpURLConnection connection, String httpMethod) throws IOException {
                super.prepareConnection(connection, httpMethod);
                connection.setInstanceFollowRedirects(false);
            }
        };
        requestFactory.setConnectTimeout(10_000);
        requestFactory.setReadTimeout(30_000);
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    public AiConfigVO getConfig() {
        BizAiConfig config = findConfig(UserContext.requireCurrentUserId());
        SysAiDefaultConfig defaultConfig = findDefaultConfig();
        boolean defaultAvailable = isDefaultReady(defaultConfig);

        if (config != null && Integer.valueOf(1).equals(config.getUseDefault())) {
            if (defaultAvailable) {
                // 不向普通用户暴露管理员默认配置的 baseUrl、apiKey 与真实模型型号
                return new AiConfigVO("", "", true, SYSTEM_DEFAULT_MODEL_LABEL, true, true, "");
            }
            return new AiConfigVO(DEFAULT_BASE_URL, "", false, DEFAULT_MODEL_NAME, false, false, "");
        }

        if (config != null) {
            String plainApiKey = decryptApiKey(config.getApiKey());
            if (StringUtils.hasText(plainApiKey)) {
                return new AiConfigVO(
                        config.getBaseUrl(),
                        mask(plainApiKey),
                        true,
                        config.getModelName(),
                        false,
                        defaultAvailable,
                        "");
            }
        }
        return new AiConfigVO(
                DEFAULT_BASE_URL,
                "",
                false,
                DEFAULT_MODEL_NAME,
                false,
                defaultAvailable,
                "");
    }

    @Transactional
    public void save(AiConfigSaveRequest request) {
        Long userId = UserContext.requireCurrentUserId();
        String baseUrl = AiUrlUtils.normalize(request.getBaseUrl());
        AiUrlUtils.validateExternalUrl(baseUrl, allowPrivateUrl);
        String modelName = request.getModelName().trim();

        BizAiConfig config = findConfig(userId);
        String storedApiKey = prepareEncryptedKey(
                request.getApiKey(),
                baseUrl,
                config != null ? config.getBaseUrl() : null,
                config != null ? config.getApiKey() : null);

        upsertUserConfig(userId, 0, baseUrl, storedApiKey, modelName);
    }

    @Transactional
    public void useDefaultConfig() {
        Long userId = UserContext.requireCurrentUserId();
        SysAiDefaultConfig defaultConfig = findDefaultConfig();
        if (!isDefaultReady(defaultConfig)) {
            throw new BusinessException(400, "管理员暂未开启全站默认 AI");
        }
        upsertUserConfig(userId, 1, "", "", "");
    }

    @Transactional
    public void deleteUserConfig() {
        Long userId = UserContext.requireCurrentUserId();
        configMapper.delete(Wrappers.<BizAiConfig>lambdaQuery().eq(BizAiConfig::getUserId, userId));
    }

    private void upsertUserConfig(
            Long userId,
            int useDefault,
            String baseUrl,
            String apiKey,
            String modelName) {
        BizAiConfig config = findConfig(userId);
        if (config == null) {
            config = new BizAiConfig();
            config.setUserId(userId);
            config.setUseDefault(useDefault);
            config.setBaseUrl(baseUrl);
            config.setApiKey(apiKey);
            config.setModelName(modelName);
            try {
                configMapper.insert(config);
            } catch (DataIntegrityViolationException e) {
                BizAiConfig existing = findConfig(userId);
                if (existing == null) {
                    throw e;
                }
                existing.setUseDefault(useDefault);
                existing.setBaseUrl(baseUrl);
                existing.setApiKey(apiKey);
                existing.setModelName(modelName);
                configMapper.updateById(existing);
            }
        } else {
            config.setUseDefault(useDefault);
            config.setBaseUrl(baseUrl);
            config.setApiKey(apiKey);
            config.setModelName(modelName);
            configMapper.updateById(config);
        }
    }

    public AdminDefaultAiConfigVO getAdminDefaultConfig() {
        SysAiDefaultConfig config = findDefaultConfig();
        if (config == null) {
            return new AdminDefaultAiConfigVO(false, "", "", false, "");
        }
        String plainApiKey = decryptApiKey(config.getApiKey());
        boolean hasApiKey = StringUtils.hasText(plainApiKey);
        return new AdminDefaultAiConfigVO(
                Integer.valueOf(1).equals(config.getEnabled()),
                config.getBaseUrl() == null ? "" : config.getBaseUrl(),
                hasApiKey ? mask(plainApiKey) : "",
                hasApiKey,
                config.getModelName() == null ? "" : config.getModelName());
    }

    @Transactional
    public void saveAdminDefaultConfig(AdminDefaultAiConfigSaveRequest request) {
        boolean enabled = Boolean.TRUE.equals(request.getEnabled());
        String rawBaseUrl = request.getBaseUrl() == null ? "" : request.getBaseUrl().trim();
        String rawApiKey = request.getApiKey() == null ? "" : request.getApiKey().trim();
        String modelName = request.getModelName() == null ? "" : request.getModelName().trim();

        SysAiDefaultConfig existing = findDefaultConfig();
        String baseUrl = "";
        if (StringUtils.hasText(rawBaseUrl)) {
            baseUrl = AiUrlUtils.normalize(rawBaseUrl);
            AiUrlUtils.validateExternalUrl(baseUrl, allowPrivateUrl);
        } else if (enabled) {
            throw new BusinessException(400, "启用全站默认 AI 时接口地址不能为空");
        }

        if (enabled && !StringUtils.hasText(modelName)) {
            throw new BusinessException(400, "启用全站默认 AI 时模型名称不能为空");
        }

        String storedApiKey = "";
        if (enabled || StringUtils.hasText(rawApiKey)) {
            storedApiKey = prepareEncryptedKey(
                    rawApiKey,
                    baseUrl,
                    existing != null ? existing.getBaseUrl() : null,
                    existing != null ? existing.getApiKey() : null);
        }

        boolean isNew = existing == null;
        SysAiDefaultConfig target = isNew ? new SysAiDefaultConfig() : existing;
        target.setId(SysAiDefaultConfig.SINGLETON_ID);
        target.setEnabled(enabled ? 1 : 0);
        target.setBaseUrl(baseUrl);
        target.setApiKey(storedApiKey);
        target.setModelName(modelName);
        if (isNew) {
            defaultConfigMapper.insert(target);
        } else {
            defaultConfigMapper.updateById(target);
        }
    }

    /**
     * 代理 {baseUrl}/models，解决浏览器直连第三方 API 的 CORS 问题。
     */
    public List<String> fetchModels(ModelListRequest request) {
        String baseUrl = AiUrlUtils.normalize(request.getBaseUrl());
        AiUrlUtils.validateExternalUrl(baseUrl, allowPrivateUrl);
        BizAiConfig existing = findConfig(UserContext.requireCurrentUserId());
        String apiKey = resolvePlainKey(
                request.getApiKey(),
                baseUrl,
                existing != null ? existing.getBaseUrl() : null,
                existing != null ? existing.getApiKey() : null);
        return fetchModelsWithKey(baseUrl, apiKey);
    }

    /**
     * 管理员拉取默认 AI 模型列表。
     */
    public List<String> fetchAdminDefaultModels(ModelListRequest request) {
        String baseUrl = AiUrlUtils.normalize(request.getBaseUrl());
        AiUrlUtils.validateExternalUrl(baseUrl, allowPrivateUrl);
        SysAiDefaultConfig existing = findDefaultConfig();
        String apiKey = resolvePlainKey(
                request.getApiKey(),
                baseUrl,
                existing != null ? existing.getBaseUrl() : null,
                existing != null ? existing.getApiKey() : null);
        return fetchModelsWithKey(baseUrl, apiKey);
    }

    /**
     * 解析当前用户实际生效的 AI 配置：仅当用户主动选用系统默认或保存了个人配置时才生效。
     */
    public EffectiveAiConfig resolveEffectiveConfig(Long userId) {
        BizAiConfig userConfig = findConfig(userId);
        if (userConfig == null) {
            throw new BusinessException(400, "请先在设置中配置 AI 模型与 API Key");
        }
        if (Integer.valueOf(1).equals(userConfig.getUseDefault())) {
            SysAiDefaultConfig defaultConfig = findDefaultConfig();
            if (!isDefaultReady(defaultConfig)) {
                throw new BusinessException(400, "管理员已停用默认 AI，请重新配置");
            }
            String plainKey = decryptApiKey(defaultConfig.getApiKey());
            AiUrlUtils.validateExternalUrl(defaultConfig.getBaseUrl(), allowPrivateUrl);
            String modelName = StringUtils.hasText(defaultConfig.getModelName())
                    ? defaultConfig.getModelName() : DEFAULT_MODEL_NAME;
            return new EffectiveAiConfig(defaultConfig.getBaseUrl(), plainKey, modelName);
        }
        if (StringUtils.hasText(userConfig.getApiKey())) {
            String plainKey = decryptApiKey(userConfig.getApiKey());
            if (StringUtils.hasText(plainKey)) {
                AiUrlUtils.validateExternalUrl(userConfig.getBaseUrl(), allowPrivateUrl);
                String modelName = StringUtils.hasText(userConfig.getModelName())
                        ? userConfig.getModelName() : DEFAULT_MODEL_NAME;
                return new EffectiveAiConfig(userConfig.getBaseUrl(), plainKey, modelName);
            }
        }
        throw new BusinessException(400, "请先在设置中配置 AI 模型与 API Key");
    }

    private List<String> fetchModelsWithKey(String baseUrl, String apiKey) {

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

    /**
     * 解密数据库中存储的 API Key；对未带 enc:v1: 前缀的历史明文保持透明兼容。
     */
    public String decryptApiKey(String stored) {
        if (stored == null || stored.isEmpty()) {
            return "";
        }
        if (!stored.startsWith(ENC_PREFIX)) {
            return stored;
        }
        String encoded = stored.substring(ENC_PREFIX.length());
        try {
            byte[] combined = Base64.getDecoder().decode(encoded);
            if (combined.length <= GCM_IV_LENGTH + (GCM_TAG_BIT_LENGTH / 8)) {
                throw new IllegalArgumentException("Ciphertext too short");
            }
            byte[] iv = Arrays.copyOfRange(combined, 0, GCM_IV_LENGTH);
            byte[] ciphertext = Arrays.copyOfRange(combined, GCM_IV_LENGTH, combined.length);
            Cipher cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_BIT_LENGTH, iv));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            log.error("Decrypt stored AI API key failed", e);
            throw new BusinessException(400, "已保存的 API Key 无法解密，请重新填写并保存");
        }
    }

    private String encryptApiKey(String plainApiKey) {
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_BIT_LENGTH, iv));
            byte[] encrypted = cipher.doFinal(plainApiKey.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);
            return ENC_PREFIX + Base64.getEncoder().encodeToString(combined);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Encrypt AI API key failed", e);
        }
    }

    private static SecretKeySpec deriveKey(String secret) {
        String source = secret == null ? "" : secret;
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(source.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(hash, "AES");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    private String prepareEncryptedKey(
            String rawInput,
            String baseUrl,
            String existingBaseUrl,
            String existingEncryptedKey) {
        String rawApiKey = rawInput == null ? "" : rawInput.trim();
        if (!rawApiKey.contains("****")) {
            if (!StringUtils.hasText(rawApiKey)) {
                throw new BusinessException(400, "请填写有效的 API Key");
            }
            return encryptApiKey(rawApiKey);
        }
        if (!StringUtils.hasText(existingEncryptedKey)) {
            throw new BusinessException(400, "请填写有效的 API Key");
        }
        if (!StringUtils.hasText(baseUrl) || !AiUrlUtils.sameOrigin(baseUrl, existingBaseUrl)) {
            throw new BusinessException(400, "更改接口地址时请重新填写 API Key");
        }
        String plainApiKey = decryptApiKey(existingEncryptedKey);
        if (!StringUtils.hasText(plainApiKey)) {
            throw new BusinessException(400, "请填写有效的 API Key");
        }
        return existingEncryptedKey.startsWith(ENC_PREFIX)
                ? existingEncryptedKey
                : encryptApiKey(plainApiKey);
    }

    private String resolvePlainKey(
            String rawInput,
            String targetBaseUrl,
            String existingBaseUrl,
            String existingEncryptedKey) {
        String apiKey = rawInput == null ? "" : rawInput.trim();
        if (!apiKey.contains("****")) {
            return apiKey;
        }
        if (!StringUtils.hasText(existingEncryptedKey)) {
            throw new BusinessException(400, "请先保存 API Key");
        }
        if (!AiUrlUtils.sameOrigin(targetBaseUrl, existingBaseUrl)) {
            throw new BusinessException(400, "更改接口地址时请重新填写 API Key");
        }
        String plainApiKey = decryptApiKey(existingEncryptedKey);
        if (!StringUtils.hasText(plainApiKey)) {
            throw new BusinessException(400, "请先保存 API Key");
        }
        return plainApiKey;
    }

    private BizAiConfig findConfig(Long userId) {
        return configMapper.selectOne(Wrappers.<BizAiConfig>lambdaQuery()
                .eq(BizAiConfig::getUserId, userId));
    }

    private SysAiDefaultConfig findDefaultConfig() {
        return defaultConfigMapper.selectById(SysAiDefaultConfig.SINGLETON_ID);
    }

    private boolean isDefaultReady(SysAiDefaultConfig config) {
        if (config == null || !Integer.valueOf(1).equals(config.getEnabled())) {
            return false;
        }
        if (!StringUtils.hasText(config.getBaseUrl()) || !StringUtils.hasText(config.getApiKey())) {
            return false;
        }
        return StringUtils.hasText(decryptApiKey(config.getApiKey()));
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
