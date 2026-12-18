package com.njust.shortlink.controller;

import com.njust.shortlink.dto.CreateLinkRequest;
import com.njust.shortlink.dto.CreateLinkResponse;
import com.njust.shortlink.dto.UpdateLinkRequest;
import com.njust.shortlink.pojo.Result;
import com.njust.shortlink.pojo.ShortLink;
import com.njust.shortlink.service.LinkService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RequestMapping("/api")
@RestController
@Slf4j
public class LinkController {

    @Autowired
    private LinkService linkService;

    @PostMapping("/links")
    public Result<CreateLinkResponse> createLink(@Valid @RequestBody CreateLinkRequest request,
                                                 @RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        Long userId = Long.valueOf(current.id());
        CreateLinkResponse response = linkService.createLink(request, userId);
        log.info("Generated short URL: {}", response.getShortUrl());
        return Result.success(response);
    }

    @GetMapping("/links")
    public Result<List<ShortLink>> listShortLinks() {
        List<ShortLink> shortLinks = linkService.listShortLinks();
        return Result.success(shortLinks);
    }

    @PatchMapping("/links/{id}")
    public Result<ShortLink> updateLinkStatus(@PathVariable Long id, @Valid @RequestBody UpdateLinkRequest request) {
        if (id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "id 必须为正整数");
        }
        ShortLink shortLink = linkService.updateLinkStatus(id, request);
        return Result.success(shortLink);
    }


}
