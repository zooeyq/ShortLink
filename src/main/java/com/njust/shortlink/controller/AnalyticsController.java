package com.njust.shortlink.controller;

import com.njust.shortlink.dto.AnalyticsOverview;
import com.njust.shortlink.dto.LinkAnalytics;
import com.njust.shortlink.dto.VisitorInsights;
import com.njust.shortlink.pojo.Result;
import com.njust.shortlink.service.AnalyticsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RequestMapping("/api/analytics")
@RestController
public class AnalyticsController {

    @Autowired
    private AnalyticsService analyticsService;

    @GetMapping("/overview")
    public Result<AnalyticsOverview> overview(@RequestParam(defaultValue = "7") int days,
                                              @RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        return Result.success(analyticsService.getOverview(Long.valueOf(current.id()), days));
    }

    @GetMapping("/links/{id}")
    public Result<LinkAnalytics> linkAnalytics(@PathVariable Long id,
                                               @RequestParam(defaultValue = "7") int days,
                                               @RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        return Result.success(analyticsService.getLinkAnalytics(id, Long.valueOf(current.id()), days));
    }

    @GetMapping("/insights")
    public Result<VisitorInsights> insights(@RequestParam(defaultValue = "7") int days,
                                            @RequestParam(required = false) Long linkId,
                                            @RequestAttribute(AuthController.SESSION_USER) AuthController.LoginUser current) {
        return Result.success(analyticsService.getInsights(Long.valueOf(current.id()), linkId, days));
    }
}
