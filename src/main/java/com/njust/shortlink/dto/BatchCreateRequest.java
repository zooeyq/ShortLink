package com.njust.shortlink.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class BatchCreateRequest {
    @NotEmpty(message = "请至少提供一条短链接")
    @Size(max = 100, message = "单次最多创建 100 条短链接")
    private List<@Valid CreateLinkRequest> links;
}
