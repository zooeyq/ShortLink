package com.njust.shortlink.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 创建短链接的响应 DTO
 */
@Data
public class CreateLinkResponse {
    private Long id; // 数据库主键，用于后续启用/停用
    private String shortUrl;    // 短链接地址
    private String shortCode;   // 短码
    private String remark;
    private String originalUrl; // 原始网址

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime expiresAt; // 过期时间

    private Long groupId; // 所属分组 ID
}
