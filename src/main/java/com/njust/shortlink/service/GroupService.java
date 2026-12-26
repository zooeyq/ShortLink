package com.njust.shortlink.service;

import com.njust.shortlink.dto.GroupRequest;
import com.njust.shortlink.pojo.LinkGroup;

import java.util.List;

public interface GroupService {
    List<LinkGroup> list(Long userId);

    LinkGroup create(Long userId, GroupRequest request);

    LinkGroup rename(Long id, Long userId, GroupRequest request);

    void delete(Long id, Long userId);

    List<LinkGroup> reorder(Long userId, List<Long> groupIds);
}
