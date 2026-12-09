package com.rainan.ledger.common;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;

/**
 * OpenAI 兼容接口地址处理与 SSRF 防护校验。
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

    /**
     * 校验外部 AI 接口地址，阻止非法协议、内嵌认证信息及指向内网/本机的 SSRF 地址。
     */
    public static void validateExternalUrl(String baseUrl, boolean allowPrivate) {
        URI uri = parseHttpUri(baseUrl);
        if (uri == null) {
            throw new BusinessException(400, "接口地址需为合法的 http:// 或 https:// 地址");
        }
        if (uri.getRawUserInfo() != null) {
            throw new BusinessException(400, "接口地址不允许包含认证信息");
        }
        int port = uri.getPort();
        if (port != -1 && (port < 1 || port > 65535)) {
            throw new BusinessException(400, "接口地址端口不合法");
        }
        if (allowPrivate) {
            return;
        }

        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(uri.getHost());
        } catch (UnknownHostException e) {
            throw new BusinessException(400, "接口地址域名无法解析");
        }
        if (addresses.length == 0) {
            throw new BusinessException(400, "接口地址域名无法解析");
        }
        for (InetAddress address : addresses) {
            if (isPrivateOrRestrictedAddress(address)) {
                throw new BusinessException(400, "接口地址不允许指向内网或本机地址");
            }
        }
    }

    /**
     * 比较两个 URL 是否同源（协议、忽略大小写的主机名、有效端口一致）。
     */
    public static boolean sameOrigin(String urlA, String urlB) {
        URI uriA = parseHttpUri(urlA);
        URI uriB = parseHttpUri(urlB);
        if (uriA == null || uriB == null) {
            return false;
        }
        return uriA.getScheme().equalsIgnoreCase(uriB.getScheme())
                && uriA.getHost().equalsIgnoreCase(uriB.getHost())
                && effectivePort(uriA) == effectivePort(uriB);
    }

    private static URI parseHttpUri(String rawUrl) {
        String normalized = normalize(rawUrl);
        if (normalized.isEmpty()) {
            return null;
        }
        URI uri;
        try {
            uri = new URI(normalized);
        } catch (URISyntaxException e) {
            return null;
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || host == null || host.isBlank()) {
            return null;
        }
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
            return null;
        }
        return uri;
    }

    private static int effectivePort(URI uri) {
        int port = uri.getPort();
        if (port != -1) {
            return port;
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private static boolean isPrivateOrRestrictedAddress(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        if (bytes.length == 4) {
            return isRestrictedIpv4(bytes[0] & 0xFF, bytes[1] & 0xFF);
        }
        if (bytes.length == 16) {
            int first = bytes[0] & 0xFF;
            int second = bytes[1] & 0xFF;
            // fc00::/7 (Unique Local IPv6)
            if ((first & 0xFE) == 0xFC) {
                return true;
            }
            // fe80::/10 (Link-Local IPv6)
            if (first == 0xFE && (second & 0xC0) == 0x80) {
                return true;
            }
            // ::ffff:0:0/96 (IPv4-mapped IPv6)
            if (isIpv4MappedIpv6(bytes)) {
                return isRestrictedIpv4(bytes[12] & 0xFF, bytes[13] & 0xFF);
            }
        }
        return false;
    }

    private static boolean isRestrictedIpv4(int b0, int b1) {
        // 0.0.0.0/8 (this network)
        if (b0 == 0) {
            return true;
        }
        // 10.0.0.0/8 (RFC1918)
        if (b0 == 10) {
            return true;
        }
        // 100.64.0.0/10 (Carrier-Grade NAT, RFC6598)
        if (b0 == 100 && (b1 & 0xC0) == 64) {
            return true;
        }
        // 127.0.0.0/8 (loopback)
        if (b0 == 127) {
            return true;
        }
        // 169.254.0.0/16 (link-local)
        if (b0 == 169 && b1 == 254) {
            return true;
        }
        // 172.16.0.0/12 (RFC1918)
        if (b0 == 172 && (b1 & 0xF0) == 16) {
            return true;
        }
        // 192.168.0.0/16 (RFC1918)
        if (b0 == 192 && b1 == 168) {
            return true;
        }
        // 240.0.0.0/4 (reserved / broadcast)
        return b0 >= 240;
    }

    private static boolean isIpv4MappedIpv6(byte[] bytes) {
        for (int i = 0; i < 10; i++) {
            if (bytes[i] != 0) {
                return false;
            }
        }
        return (bytes[10] & 0xFF) == 0xFF && (bytes[11] & 0xFF) == 0xFF;
    }
}
