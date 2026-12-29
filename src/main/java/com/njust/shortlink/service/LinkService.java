package com.njust.shortlink.service;

import com.njust.shortlink.dto.CreateLinkRequest;
import com.njust.shortlink.dto.CreateLinkResponse;
import com.njust.shortlink.dto.ClickEvent;
import com.njust.shortlink.pojo.ShortLink;
import com.njust.shortlink.dto.UpdateLinkRequest;

import tools.jackson.databind.JsonNode;

import java.util.List;

public interface LinkService {
    CreateLinkResponse createLink(CreateLinkRequest request, Long userId);

    ShortLink getShortLinkByShortCode(String shortCode);

    List<ShortLink> listShortLinks(Long userId);

    ShortLink updateLinkStatus(Long id, UpdateLinkRequest request, Long userId);

    ShortLink updateLinkRemark(Long id, JsonNode remark, Long userId);

    void deleteLink(Long id, Long userId);

    void recordVisit(Long linkId, String referrer, String userAgent);

    void recordVisit(ClickEvent event);

    ShortLink moveLinkGroup(Long id, Long groupId, Long userId);
}
