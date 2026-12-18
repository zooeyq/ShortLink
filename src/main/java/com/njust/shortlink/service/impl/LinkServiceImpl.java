package com.njust.shortlink.service.impl;

import com.njust.shortlink.mapper.LinkMapper;
import com.njust.shortlink.dto.CreateLinkRequest;
import com.njust.shortlink.dto.CreateLinkResponse;
import com.njust.shortlink.pojo.ShortLink;
import com.njust.shortlink.dto.UpdateLinkRequest;
import com.njust.shortlink.service.LinkService;
import com.njust.shortlink.utils.ShortCodeUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
public class LinkServiceImpl implements LinkService {

    @Value("${short-link.base-url:http://localhost:8080}")
    private String baseUrl;

    @Autowired
    private LinkMapper linkMapper;

    @Override
    public CreateLinkResponse createLink(CreateLinkRequest request, Long userId) {
        // 生成短码
        String shortCode = ShortCodeUtil.generate();

        // 构建持久化对象
        ShortLink shortLink = new ShortLink();
        shortLink.setUserId(userId);
        shortLink.setShortCode(shortCode);
        shortLink.setOriginalUrl(request.getOriginalUrl());
        shortLink.setEnabled(true);
        shortLink.setExpiresAt(request.getExpiresAt());

        // 持久化到数据库
        insertWithRetry(shortLink);
        shortCode = shortLink.getShortCode();
        String shortUrl = buildShortUrl(shortCode);
        log.info("Saved short link to database with ID: {}", shortLink.getId());

        // 构建响应 DTO
        CreateLinkResponse response = new CreateLinkResponse();
        response.setId(shortLink.getId());
        response.setShortUrl(shortUrl);
        response.setShortCode(shortCode);
        response.setOriginalUrl(request.getOriginalUrl());
        response.setExpiresAt(request.getExpiresAt());

        log.info("Generated short URL: {}", shortUrl);
        return response;
    }

    @Override
    public ShortLink getShortLinkByShortCode(String shortCode) {
        ShortLink shortLink = linkMapper.selectByShortCode(shortCode);
        if (shortLink == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "短链接不存在");
        }
        if (!Boolean.TRUE.equals(shortLink.getEnabled())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "短链接已停用");
        }
        LocalDateTime expiresAt = shortLink.getExpiresAt();
        if (expiresAt != null && !expiresAt.isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.GONE, "短链接已过期");
        }
        return shortLink;
    }

    @Override
    public List<ShortLink> listShortLinks(Long userId) {
        List<ShortLink> shortLinks = linkMapper.selectAll(userId);
        shortLinks.forEach(shortLink -> shortLink.setShortUrl(buildShortUrl(shortLink.getShortCode())));
        return shortLinks;
    }

    @Override
    @Transactional
    public ShortLink updateLinkStatus(Long id, UpdateLinkRequest request, Long userId) {
        if (id == null || id <= 0 || request == null || request.getEnabled() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "id 必须为正整数且 enabled 不能为空");
        }
        // 更新先获取行锁，再读取记录；不能以行数为 0 判断不存在，重复设置也可能为 0。
        linkMapper.updateEnabled(id, request.getEnabled(), userId);
        ShortLink updated = linkMapper.selectById(id, userId);
        if (updated == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "短链接不存在");
        }
        updated.setShortUrl(buildShortUrl(updated.getShortCode()));
        return updated;
    }

    private String buildShortUrl(String shortCode) {
        return baseUrl.replaceAll("/+$", "") + "/s/" + shortCode;
    }

    private void insertWithRetry(ShortLink shortLink) {
        for (int attempt = 0; attempt < 5; attempt++) {
            try {
                linkMapper.insert(shortLink);
                return;
            } catch (DuplicateKeyException exception) {
                if (attempt == 4) {
                    throw exception;
                }
                shortLink.setShortCode(ShortCodeUtil.generate());
            }
        }
    }
}
