package com.njust.shortlink.service.impl;

import com.njust.shortlink.dto.GroupRequest;
import com.njust.shortlink.mapper.GroupMapper;
import com.njust.shortlink.mapper.LinkLifecycleMapper;
import com.njust.shortlink.pojo.LinkGroup;
import com.njust.shortlink.service.GroupService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
public class GroupServiceImpl implements GroupService {
    private final GroupMapper groupMapper;
    private final LinkLifecycleMapper lifecycleMapper;

    public GroupServiceImpl(GroupMapper groupMapper, LinkLifecycleMapper lifecycleMapper) {
        this.groupMapper = groupMapper;
        this.lifecycleMapper = lifecycleMapper;
    }

    @Override
    public List<LinkGroup> list(Long userId) {
        return groupMapper.selectAllByUser(userId);
    }

    @Override
    public LinkGroup create(Long userId, GroupRequest request) {
        String name = normalizeName(request);
        Integer max = groupMapper.selectMaxSortOrder(userId);
        LinkGroup group = new LinkGroup();
        group.setUserId(userId);
        group.setName(name);
        group.setSortOrder(max == null ? 0 : max + 1);
        try {
            groupMapper.insert(group);
        } catch (DuplicateKeyException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "已有同名分组，请换一个名字");
        }
        return groupMapper.selectById(group.getId(), userId);
    }

    @Override
    public LinkGroup rename(Long id, Long userId, GroupRequest request) {
        requireId(id);
        LinkGroup existing = groupMapper.selectById(id, userId);
        if (existing == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "分组不存在");
        }
        String name = normalizeName(request);
        try {
            groupMapper.rename(id, userId, name);
        } catch (DuplicateKeyException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "已有同名分组，请换一个名字");
        }
        LinkGroup updated = groupMapper.selectById(id, userId);
        updated.setLinkCount(existing.getLinkCount());
        return updated;
    }

    @Override
    @Transactional
    public void delete(Long id, Long userId) {
        requireId(id);
        if (groupMapper.selectById(id, userId) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "分组不存在");
        }
        // 先解除引用，再删除分组；回收站里的链接同样不能留下悬空 group_id。
        lifecycleMapper.clearGroup(id, userId);
        groupMapper.delete(id, userId);
    }

    @Override
    @Transactional
    public List<LinkGroup> reorder(Long userId, List<Long> groupIds) {
        if (groupIds == null || groupIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "分组顺序不能为空");
        }
        List<LinkGroup> existing = groupMapper.selectAllByUser(userId);
        Set<Long> desired = new HashSet<>(groupIds);
        Set<Long> actual = new HashSet<>();
        for (LinkGroup group : existing) {
            actual.add(group.getId());
        }
        if (desired.size() != groupIds.size() || !desired.equals(actual)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "分组列表已变化，请刷新后重试");
        }
        for (int i = 0; i < groupIds.size(); i++) {
            if (!Objects.equals(groupIds.get(i), existing.get(i).getId()) || existing.get(i).getSortOrder() != i) {
                groupMapper.updateOrder(groupIds.get(i), userId, i);
            }
        }
        return groupMapper.selectAllByUser(userId);
    }

    private String normalizeName(GroupRequest request) {
        if (request == null || request.getName() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "分组名称不能为空");
        }
        String name = request.getName().trim();
        if (name.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "分组名称不能为空");
        }
        if (name.length() > 32) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "分组名称不能超过 32 个字符");
        }
        return name;
    }

    private void requireId(Long id) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "分组 ID 必须为正整数");
        }
    }
}
