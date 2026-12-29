package com.njust.shortlink.service.impl;

import com.njust.shortlink.mapper.LinkAccessMapper;
import com.njust.shortlink.mapper.ClickBatchMapper;
import com.njust.shortlink.mapper.GroupMapper;
import com.njust.shortlink.mapper.LinkLifecycleMapper;
import com.njust.shortlink.mapper.LinkMapper;
import com.njust.shortlink.cache.LinkCacheService;
import com.njust.shortlink.dto.ClickEvent;
import com.njust.shortlink.dto.CreateLinkRequest;
import com.njust.shortlink.dto.CreateLinkResponse;
import com.njust.shortlink.pojo.ShortLink;
import com.njust.shortlink.dto.UpdateLinkRequest;
import com.njust.shortlink.service.LinkService;
import com.njust.shortlink.service.ClickEventBuffer;
import com.njust.shortlink.utils.ShortCodeUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDateTime;
import tools.jackson.databind.JsonNode;

import java.util.List;

@Slf4j
@Service
public class LinkServiceImpl implements LinkService {

    @Value("${short-link.base-url:http://localhost:8080}")
    private String baseUrl;

    @Autowired
    private LinkMapper linkMapper;

    @Autowired
    private LinkAccessMapper linkAccessMapper;

    @Autowired(required = false)
    private LinkLifecycleMapper lifecycleMapper;

    @Autowired(required = false)
    private GroupMapper groupMapper;

    @Autowired(required = false)
    private LinkCacheService linkCacheService;

    @Autowired(required = false)
    private ClickEventBuffer clickEventBuffer;

    @Autowired(required = false)
    private ClickBatchMapper clickBatchMapper;

    @Override
    public CreateLinkResponse createLink(CreateLinkRequest request, Long userId) {
        String remark = normalizeRemark(request.getRemark());
        String customCode = request.getCustomCode();
        boolean usesCustomCode = customCode != null;
        // 自定义短码由用户指定；自动短码则由安全随机数生成。
        String shortCode = usesCustomCode ? customCode : ShortCodeUtil.generate();

        // 构建持久化对象
        ShortLink shortLink = new ShortLink();
        shortLink.setUserId(userId);
        shortLink.setShortCode(shortCode);
        shortLink.setOriginalUrl(request.getOriginalUrl());
        shortLink.setRemark(remark);
        shortLink.setEnabled(true);
        shortLink.setExpiresAt(request.getExpiresAt());
        if (request.getGroupId() != null) {
            validateGroup(request.getGroupId(), userId);
            shortLink.setGroupId(request.getGroupId());
        }

        // 自定义短码冲突时不改写用户输入，直接返回 409；自动短码冲突则重试。
        if (usesCustomCode) {
            try {
                linkMapper.insert(shortLink);
            } catch (DuplicateKeyException exception) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "该自定义短码已被占用，请换一个");
            }
        } else {
            insertWithRetry(shortLink);
        }
        shortCode = shortLink.getShortCode();
        String shortUrl = buildShortUrl(shortCode);
        log.info("Saved short link to database with ID: {}", shortLink.getId());

        // 构建响应 DTO
        CreateLinkResponse response = new CreateLinkResponse();
        response.setId(shortLink.getId());
        response.setShortUrl(shortUrl);
        response.setShortCode(shortCode);
        response.setOriginalUrl(request.getOriginalUrl());
        response.setRemark(remark);
        response.setExpiresAt(request.getExpiresAt());
        response.setGroupId(request.getGroupId());

        if (linkCacheService != null) {
            afterCommit(() -> linkCacheService.afterCreate(shortLink));
        }

        log.info("Generated short URL: {}", shortUrl);
        return response;
    }

    @Override
    public ShortLink getShortLinkByShortCode(String shortCode) {
        ShortLink shortLink = linkCacheService == null
                ? linkMapper.selectByShortCode(shortCode)
                : linkCacheService.get(shortCode);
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
        if (linkCacheService != null) {
            afterCommit(() -> linkCacheService.invalidate(updated.getShortCode()));
        }
        return updated;
    }

    @Override
    @Transactional
    public ShortLink updateLinkRemark(Long id, JsonNode remark, Long userId) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "id 必须为正整数");
        }
        lifecycleMapper.updateRemark(id, normalizeRemark(remark), userId);
        ShortLink updated = linkMapper.selectById(id, userId);
        if (updated == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "短链接不存在");
        }
        updated.setShortUrl(buildShortUrl(updated.getShortCode()));
        return updated;
    }

    private static String normalizeRemark(JsonNode value) {
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isString()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "备注必须为字符串或 null");
        }
        String remark = value.asString().replaceAll("(?U)^\\s+|\\s+$", "");
        if (remark.codePointCount(0, remark.length()) > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "备注最多 100 个字符");
        }
        return remark.isEmpty() ? null : remark;
    }

    @Override
    @Transactional
    public void deleteLink(Long id, Long userId) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "id 必须为正整数");
        }
        ShortLink existing = linkMapper.selectById(id, userId);
        if (existing == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "短链接不存在");
        }
        if (lifecycleMapper != null) {
            if (lifecycleMapper.softDelete(id, userId, LocalDateTime.now()) == 0) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "短链接不存在");
            }
            if (linkCacheService != null) {
                afterCommit(() -> linkCacheService.invalidate(existing.getShortCode()));
            }
        } else if (linkMapper.deleteById(id, userId) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "短链接不存在");
        }
    }

    @Override
    @Transactional
    public ShortLink moveLinkGroup(Long id, Long groupId, Long userId) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "id 必须为正整数");
        }
        if (linkMapper.selectById(id, userId) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "短链接不存在");
        }
        if (groupId != null) {
            validateGroup(groupId, userId);
        }
        if (lifecycleMapper == null || lifecycleMapper.updateGroup(id, userId, groupId) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "短链接不存在");
        }
        ShortLink updated = linkMapper.selectById(id, userId);
        updated.setShortUrl(buildShortUrl(updated.getShortCode()));
        return updated;
    }

    @Override
    public void recordVisit(Long linkId, String referrer, String userAgent) {
        linkAccessMapper.insert(
                linkId,
                LocalDateTime.now(),
                truncate(referrer, 512),
                truncate(userAgent, 512)
        );
    }

    @Override
    public void recordVisit(ClickEvent event) {
        if (event == null || event.linkId() == null) {
            return;
        }
        if (clickEventBuffer != null) {
            clickEventBuffer.record(event);
            return;
        }
        if (clickBatchMapper != null) {
            clickBatchMapper.insertBatch(List.of(event));
            return;
        }
        recordVisit(event.linkId(), event.referrer(), event.userAgent());
    }

    private void validateGroup(Long groupId, Long userId) {
        if (groupId <= 0 || groupMapper == null || groupMapper.selectById(groupId, userId) == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "分组不存在");
        }
    }

    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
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
