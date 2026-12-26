package com.njust.shortlink.utils;

import jakarta.servlet.http.HttpServletRequest;

public final class RequestInfo {
    private RequestInfo() {
    }

    /**
     * 只信任本机反向代理传入的 X-Forwarded-For 首项；其他来源不能伪造客户端 IP。
     */
    public static String clientIp(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        boolean loopback = "127.0.0.1".equals(remote) || "0:0:0:0:0:0:0:1".equals(remote) || "::1".equals(remote);
        if (loopback) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return UserAgentParser.truncate(forwarded.split(",", 2)[0].trim(), 45);
            }
        }
        return remote == null ? "unknown" : UserAgentParser.truncate(remote, 45);
    }
}
