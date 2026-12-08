package com.njust.shortlink.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

// 请求参数：启用或停用短链接
@Data
public class UpdateLinkRequest {
    @NotNull(message = "enabled 不能为空")
    private Boolean enabled;
}