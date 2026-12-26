package com.njust.shortlink.controller;

import com.njust.shortlink.dto.GroupOrderRequest;
import com.njust.shortlink.dto.GroupRequest;
import com.njust.shortlink.pojo.LinkGroup;
import com.njust.shortlink.pojo.Result;
import com.njust.shortlink.service.GroupService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/groups")
public class GroupController {
    private final GroupService groupService;

    public GroupController(GroupService groupService) {
        this.groupService = groupService;
    }

    @GetMapping
    public Result<List<LinkGroup>> list(@RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        return Result.success(groupService.list(userId(current)));
    }

    @PostMapping
    public Result<LinkGroup> create(@Valid @RequestBody GroupRequest request,
                                    @RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        return Result.success(groupService.create(userId(current), request));
    }

    @PatchMapping("/{id}")
    public Result<LinkGroup> rename(@PathVariable Long id, @Valid @RequestBody GroupRequest request,
                                    @RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        return Result.success(groupService.rename(id, userId(current), request));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id,
                               @RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        groupService.delete(id, userId(current));
        return Result.success();
    }

    @PutMapping("/order")
    public Result<List<LinkGroup>> reorder(@Valid @RequestBody GroupOrderRequest request,
                                           @RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        return Result.success(groupService.reorder(userId(current), request.getGroupIds()));
    }

    private Long userId(AuthController.LoginUser current) {
        return Long.valueOf(current.id());
    }
}
