package com.njust.shortlink.service;

import com.njust.shortlink.cache.LinkCacheService;
import com.njust.shortlink.mapper.LinkLifecycleMapper;
import com.njust.shortlink.mapper.LinkMapper;
import com.njust.shortlink.pojo.ShortLink;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;

@Service
public class RecycleBinService {
    private final LinkLifecycleMapper lifecycleMapper;
    private final LinkMapper linkMapper;

    @Autowired(required = false)
    private LinkCacheService linkCacheService;

    @Value("${short-link.base-url:http://localhost:8080}")
    private String baseUrl;

    public RecycleBinService(LinkLifecycleMapper lifecycleMapper, LinkMapper linkMapper) {
        this.lifecycleMapper = lifecycleMapper;
        this.linkMapper = linkMapper;
    }

    public List<ShortLink> list(Long userId, String keyword) {
        List<ShortLink> links = lifecycleMapper.selectDeleted(userId);
        String needle = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        return links.stream()
                .filter(link -> needle.isEmpty() || contains(link.getShortCode(), needle)
                        || contains(link.getRemark(), needle) || contains(link.getOriginalUrl(), needle) || contains(link.getGroupName(), needle))
                .peek(this::fillShortUrl)
                .toList();
    }

    public ShortLink restore(Long id, Long userId) {
        requireId(id);
        if (lifecycleMapper.restore(id, userId) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "回收站中不存在这条短链接");
        }
        ShortLink restored = linkMapper.selectById(id, userId);
        if (restored == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "短链接不存在");
        }
        fillShortUrl(restored);
        if (linkCacheService != null) {
            linkCacheService.afterCreate(restored);
        }
        return restored;
    }

    public void purge(Long id, Long userId) {
        requireId(id);
        ShortLink deleted = lifecycleMapper.selectDeletedById(id, userId);
        if (deleted == null || lifecycleMapper.purge(id, userId) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "回收站中不存在这条短链接");
        }
        if (linkCacheService != null) {
            linkCacheService.invalidate(deleted.getShortCode());
        }
    }

    @Transactional
    public int purgeAll(Long userId) {
        List<ShortLink> deleted = lifecycleMapper.selectDeleted(userId);
        int count = lifecycleMapper.purgeAllDeleted(userId);
        if (linkCacheService != null) {
            for (ShortLink link : deleted) {
                linkCacheService.invalidate(link.getShortCode());
            }
        }
        return count;
    }

    private void fillShortUrl(ShortLink link) {
        link.setShortUrl(baseUrl.replaceAll("/+$", "") + "/s/" + link.getShortCode());
    }

    private boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    private void requireId(Long id) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "id 必须为正整数");
        }
    }
}
