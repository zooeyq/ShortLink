package com.njust.shortlink.dto;

import java.time.LocalDateTime;

/**
 * 由一次重定向请求产生的访问事件。时间取请求进入应用的时刻，异步落库时不重新取时间。
 */
public record ClickEvent(
        Long linkId,
        LocalDateTime accessedAt,
        String referrer,
        String userAgent,
        String visitorHash,
        String device,
        String browser,
        String os,
        String source
) {
}
