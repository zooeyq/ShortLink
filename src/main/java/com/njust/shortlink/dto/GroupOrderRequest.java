package com.njust.shortlink.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class GroupOrderRequest {
    @NotEmpty(message = "分组顺序不能为空")
    private List<@NotNull(message = "分组 ID 不能为空") Long> groupIds;
}
