package com.njust.shortlink.controller;

import com.njust.shortlink.pojo.Result;
import com.njust.shortlink.pojo.ShortLink;
import com.njust.shortlink.service.RecycleBinService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/recycle-bin")
public class RecycleBinController {
    private final RecycleBinService recycleBinService;

    public RecycleBinController(RecycleBinService recycleBinService) {
        this.recycleBinService = recycleBinService;
    }

    @GetMapping
    public Result<List<ShortLink>> list(@RequestParam(required = false) String keyword,
                                        @RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        return Result.success(recycleBinService.list(Long.valueOf(current.id()), keyword));
    }

    @PostMapping("/{id}/restore")
    public Result<ShortLink> restore(@PathVariable Long id,
                                     @RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        return Result.success(recycleBinService.restore(id, Long.valueOf(current.id())));
    }

    @DeleteMapping("/{id}")
    public Result<Void> purge(@PathVariable Long id,
                              @RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        recycleBinService.purge(id, Long.valueOf(current.id()));
        return Result.success();
    }

    @DeleteMapping
    public Result<Integer> purgeAll(@RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        return Result.success(recycleBinService.purgeAll(Long.valueOf(current.id())));
    }
}
