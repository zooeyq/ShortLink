package com.njust.shortlink.pojo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import java.time.LocalDateTime;

@Data
public class ShortLink {

    private Long id; //主键

    private Long userId; //创建人ID，对应用户表主键，不能为空

    private String shortCode;  //短链接唯一标识

    private String originalUrl; //原网址

    private Boolean enabled; //是否启用
    private String shortUrl;    // 短链接地址

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime expiresAt; //过期时间

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt; //创建时间

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updatedAt; //最后修改时间
}
