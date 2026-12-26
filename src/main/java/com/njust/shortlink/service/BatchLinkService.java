package com.njust.shortlink.service;

import com.njust.shortlink.dto.BatchCreateRequest;
import com.njust.shortlink.dto.BatchCreateResponse;
import com.njust.shortlink.dto.CreateLinkRequest;
import com.njust.shortlink.dto.CreateLinkResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class BatchLinkService {
    private final LinkService linkService;

    public BatchLinkService(LinkService linkService) {
        this.linkService = linkService;
    }

    /**
     * 单事务批量创建：任意一条失败（例如自定义短码冲突）时整批回滚，不留下半成品。
     */
    @Transactional
    public BatchCreateResponse createBatch(BatchCreateRequest request, Long userId) {
        List<CreateLinkResponse> links = new ArrayList<>();
        for (CreateLinkRequest item : request.getLinks()) {
            links.add(linkService.createLink(item, userId));
        }
        return new BatchCreateResponse(links.size(), links);
    }
}
