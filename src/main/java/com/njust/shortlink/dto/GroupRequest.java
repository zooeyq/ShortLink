package com.njust.shortlink.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class GroupRequest {
    @NotBlank(message = "分组名称不能为空")
    @Size(max = 32, message = "分组名称不能超过 32 个字符")
    private String name;
}
