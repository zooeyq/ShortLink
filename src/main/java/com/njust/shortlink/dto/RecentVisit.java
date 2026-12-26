package com.njust.shortlink.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class RecentVisit {
    private Long linkId;
    private String shortCode;
    private String shortUrl;
    private String originalUrl;
    private String referrer;
    private String device;
    private String browser;
    private String os;
    private String source;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime accessedAt;
}
