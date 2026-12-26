package com.njust.shortlink.controller;

import com.njust.shortlink.dto.ClickEvent;
import com.njust.shortlink.pojo.ShortLink;
import com.njust.shortlink.service.LinkService;
import com.njust.shortlink.service.RateLimitService;
import com.njust.shortlink.utils.RequestInfo;
import com.njust.shortlink.utils.UserAgentParser;
import com.njust.shortlink.utils.VisitorIdentity;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.LocalDateTime;

@RestController
@Slf4j
public class RedirectController {

    @Autowired
    private LinkService linkService;

    @Autowired(required = false)
    private RateLimitService rateLimitService;

    @Autowired(required = false)
    private VisitorIdentity visitorIdentity;

    @GetMapping("/s/{shortCode}")
    public ResponseEntity<Void> redirect(@PathVariable("shortCode") String shortCode, HttpServletRequest request) {
        String clientIp = RequestInfo.clientIp(request);
        if (rateLimitService != null) {
            rateLimitService.checkRedirect(clientIp);
        }
        ShortLink shortLink = linkService.getShortLinkByShortCode(shortCode);
        try {
            String referrer = UserAgentParser.truncate(request.getHeader("Referer"), 512);
            String userAgent = UserAgentParser.truncate(request.getHeader("User-Agent"), 512);
            UserAgentParser.ParsedUserAgent parsed = UserAgentParser.parse(userAgent);
            String visitorHash = visitorIdentity == null ? null : visitorIdentity.hash(clientIp, userAgent);
            linkService.recordVisit(new ClickEvent(
                    shortLink.getId(), LocalDateTime.now(), referrer, userAgent, visitorHash,
                    parsed.device(), parsed.browser(), parsed.os(), UserAgentParser.source(referrer)
            ));
        } catch (RuntimeException exception) {
            // 访问记录是旁路数据，写入失败不应影响用户跳转。
            log.warn("Failed to record visit for link {}: {}", shortLink.getId(), exception.getMessage());
        }
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(shortLink.getOriginalUrl()))
                .cacheControl(CacheControl.noStore())
                .build();
    }
}
