package com.njust.shortlink.controller;

import com.njust.shortlink.dto.BatchCreateRequest;
import com.njust.shortlink.dto.BatchCreateResponse;
import com.njust.shortlink.dto.CreateLinkRequest;
import com.njust.shortlink.dto.CreateLinkResponse;
import com.njust.shortlink.dto.MoveLinkGroupRequest;
import com.njust.shortlink.dto.UpdateLinkRequest;
import com.njust.shortlink.pojo.Result;
import com.njust.shortlink.pojo.ShortLink;
import com.njust.shortlink.service.BatchLinkService;
import com.njust.shortlink.service.LinkService;
import com.njust.shortlink.service.RateLimitService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.JsonNode;

import java.util.List;

@RequestMapping("/api")
@RestController
@Slf4j
public class LinkController {

    @Autowired
    private LinkService linkService;

    @Autowired(required = false)
    private RateLimitService rateLimitService;

    @Autowired(required = false)
    private BatchLinkService batchLinkService;

    @PostMapping("/links")
    public Result<CreateLinkResponse> createLink(@Valid @RequestBody CreateLinkRequest request,
                                                 @RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        Long userId = Long.valueOf(current.id());
        if (rateLimitService != null) {
            rateLimitService.checkCreate(userId);
        }
        CreateLinkResponse response = linkService.createLink(request, userId);
        log.info("Generated short URL: {}", response.getShortUrl());
        return Result.success(response);
    }

    @PostMapping("/links/batch")
    public Result<BatchCreateResponse> createBatch(@Valid @RequestBody BatchCreateRequest request,
                                                     @RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        if (batchLinkService == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "批量创建服务未启用");
        }
        Long userId = Long.valueOf(current.id());
        if (rateLimitService != null) {
            rateLimitService.checkBatch(userId, request.getLinks().size());
        }
        return Result.success(batchLinkService.createBatch(request, userId));
    }

    @GetMapping("/links")
    public Result<List<ShortLink>> listShortLinks(@RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        Long userId = Long.valueOf(current.id());
        List<ShortLink> shortLinks = linkService.listShortLinks(userId);
        return Result.success(shortLinks);
    }

    @PatchMapping("/links/{id}")
    public Result<ShortLink> updateLinkStatus(@PathVariable Long id, @Valid @RequestBody UpdateLinkRequest request, @RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        Long userId = Long.valueOf(current.id());
        if (id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "id 必须为正整数");
        }
        ShortLink shortLink = linkService.updateLinkStatus(id, request, userId);
        return Result.success(shortLink);
    }

    @PatchMapping("/links/{id}/remark")
    public Result<ShortLink> updateLinkRemark(@PathVariable Long id, @RequestBody JsonNode request,
                                             @RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        if (!request.isObject() || !request.has("remark")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请提供 remark 字段");
        }
        return Result.success(linkService.updateLinkRemark(id, request.get("remark"), Long.valueOf(current.id())));
    }

    @DeleteMapping("/links/{id}")
    public Result<Void> deleteLink(@PathVariable Long id,
                                   @RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        if (id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "id 必须为正整数");
        }
        linkService.deleteLink(id, Long.valueOf(current.id()));
        return Result.success();
    }

    @PatchMapping("/links/{id}/group")
    public Result<ShortLink> moveLinkGroup(@PathVariable Long id, @Valid @RequestBody MoveLinkGroupRequest request,
                                           @RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        return Result.success(linkService.moveLinkGroup(id, request.getGroupId(), Long.valueOf(current.id())));
    }
}
