package com.njust.shortlink.utils;

import java.net.URI;
import java.util.Locale;

/**
 * 轻量级客户端画像：只保留隐私友好的粗粒度分类，不落原始 IP 或完整 User-Agent 之外的额外指纹。
 */
public final class UserAgentParser {
    public record ParsedUserAgent(String device, String browser, String os) {
    }

    private UserAgentParser() {
    }

    public static ParsedUserAgent parse(String userAgent) {
        String ua = userAgent == null ? "" : userAgent;
        String lower = ua.toLowerCase(Locale.ROOT);
        String browser;
        if (lower.contains("edg/") || lower.contains("edge/")) {
            browser = "Edge";
        } else if (lower.contains("opr/") || lower.contains("opera")) {
            browser = "Opera";
        } else if (lower.contains("firefox/") || lower.contains("fxios/")) {
            browser = "Firefox";
        } else if (lower.contains("chrome/") || lower.contains("crios/")) {
            browser = "Chrome";
        } else if (lower.contains("safari/") && lower.contains("version/")) {
            browser = "Safari";
        } else if (lower.contains("curl/")) {
            browser = "curl";
        } else if (lower.contains("postmanruntime/")) {
            browser = "Postman";
        } else if (lower.isBlank()) {
            browser = "未知";
        } else {
            browser = "其他";
        }

        String os;
        if (lower.contains("iphone") || lower.contains("ipad") || lower.contains("ipod")) {
            os = "iOS";
        } else if (lower.contains("android")) {
            os = "Android";
        } else if (lower.contains("windows")) {
            os = "Windows";
        } else if (lower.contains("mac os x") || lower.contains("macintosh")) {
            os = "macOS";
        } else if (lower.contains("cros")) {
            os = "ChromeOS";
        } else if (lower.contains("linux")) {
            os = "Linux";
        } else {
            os = "未知";
        }

        String device;
        if (lower.contains("bot") || lower.contains("spider") || lower.contains("crawler")
                || lower.contains("curl/") || lower.contains("postmanruntime/")) {
            device = "其他";
        } else if (lower.contains("ipad") || lower.contains("tablet")
                || (lower.contains("android") && !lower.contains("mobile"))) {
            device = "平板";
        } else if (lower.contains("mobi") || lower.contains("iphone") || lower.contains("ipod")
                || lower.contains("windows phone")) {
            device = "手机";
        } else if (lower.contains("windows") || lower.contains("macintosh") || lower.contains("x11")
                || lower.contains("linux")) {
            device = "桌面";
        } else {
            device = "未知";
        }
        return new ParsedUserAgent(device, browser, os);
    }

    public static String source(String referrer) {
        if (referrer == null || referrer.isBlank()) {
            return "直接访问";
        }
        try {
            URI uri = URI.create(referrer.trim());
            String host = uri.getHost();
            if (host != null && !host.isBlank()) {
                return truncate(host.toLowerCase(Locale.ROOT), 64);
            }
        } catch (IllegalArgumentException ignored) {
            // 非法 Referer 不能影响跳转，统一归为其他来源。
        }
        return "其他来源";
    }

    public static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
