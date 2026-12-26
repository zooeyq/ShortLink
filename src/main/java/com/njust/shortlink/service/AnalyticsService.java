package com.njust.shortlink.service;

import com.njust.shortlink.dto.AnalyticsOverview;
import com.njust.shortlink.dto.LinkAnalytics;
import com.njust.shortlink.dto.VisitorInsights;

public interface AnalyticsService {
    AnalyticsOverview getOverview(Long userId, int days);

    LinkAnalytics getLinkAnalytics(Long linkId, Long userId, int days);

    VisitorInsights getInsights(Long userId, Long linkId, int days);
}
