package com.rainan.ledger.common;

/**
 * OpenAI 兼容接口地址处理。
 */
public final class AiUrlUtils {

    private AiUrlUtils() {
    }

    /**
     * 统一存储/代理用地址：去除首尾空白与末尾斜杠。
     */
    public static String normalize(String baseUrl) {
        String value = baseUrl == null ? "" : baseUrl.trim();
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    /**
     * Spring AI 的 OpenAiApi 默认在 baseUrl 后拼接 /v1/chat/completions，
     * 因此用户填写的 .../v1 需要剥离，避免出现 /v1/v1/chat/completions。
     */
    public static String forChat(String baseUrl) {
        String value = normalize(baseUrl);
        if (value.endsWith("/v1")) {
            return value.substring(0, value.length() - 3);
        }
        return value;
    }
}
