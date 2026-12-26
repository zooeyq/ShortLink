package com.njust.shortlink.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class BatchCreateResponse {
    private int createdCount;
    private List<CreateLinkResponse> links;
}
