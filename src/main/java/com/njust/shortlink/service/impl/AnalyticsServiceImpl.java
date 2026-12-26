package com.njust.shortlink.service.impl;

import com.njust.shortlink.dto.AnalyticsOverview;
import com.njust.shortlink.dto.DailyClicks;
import com.njust.shortlink.dto.LinkAnalytics;
import com.njust.shortlink.dto.RecentVisit;
import com.njust.shortlink.dto.VisitorInsights;
import com.njust.shortlink.mapper.AnalyticsInsightsMapper;
import com.njust.shortlink.mapper.LinkAccessMapper;
import com.njust.shortlink.mapper.LinkMapper;
import com.njust.shortlink.pojo.DailyClickRow;
import com.njust.shortlink.pojo.ShortLink;
import com.njust.shortlink.service.AnalyticsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class AnalyticsServiceImpl implements AnalyticsService {

    @Autowired
    private LinkMapper linkMapper;

    @Autowired
    private LinkAccessMapper linkAccessMapper;

    @Autowired
    private AnalyticsInsightsMapper insightsMapper;

    @Value("${short-link.base-url:http://localhost:8080}")
    private String baseUrl;

    @Override
    public AnalyticsOverview getOverview(Long userId, int days) {
        validateDays(days);
        List<ShortLink> links = linkMapper.selectAll(userId);
        LocalDateTime now = LocalDateTime.now();
        long activeLinks = links.stream().filter(link -> isActive(link, now)).count();
        long totalClicks = links.stream()
                .mapToLong(link -> link.getClickCount() == null ? 0L : link.getClickCount())
                .sum();

        List<DailyClicks> daily = buildDaily(userId, null, days);
        long clicksInRange = daily.stream().mapToLong(DailyClicks::clicks).sum();
        return new AnalyticsOverview(links.size(), activeLinks, totalClicks, clicksInRange, daily);
    }

    @Override
    public LinkAnalytics getLinkAnalytics(Long linkId, Long userId, int days) {
        validateDays(days);
        if (linkId == null || linkId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "id 必须为正整数");
        }
        ShortLink link = linkMapper.selectById(linkId, userId);
        if (link == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "短链接不存在");
        }
        long totalClicks = linkAccessMapper.countByLinkId(linkId);
        List<DailyClicks> daily = buildDaily(userId, linkId, days);
        long clicksInRange = daily.stream().mapToLong(DailyClicks::clicks).sum();
        return new LinkAnalytics(linkId, totalClicks, clicksInRange, daily);
    }

    @Override
    public VisitorInsights getInsights(Long userId, Long linkId, int days) {
        validateDays(days);
        if (linkId != null) {
            if (linkId <= 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "id 必须为正整数");
            }
            if (linkMapper.selectById(linkId, userId) == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "短链接不存在");
            }
        }
        LocalDateTime since = LocalDate.now().minusDays(days - 1L).atStartOfDay();
        List<DailyClicks> daily = buildDaily(userId, linkId, days);
        VisitorInsights insights = new VisitorInsights();
        insights.setClicksInRange(daily.stream().mapToLong(DailyClicks::clicks).sum());
        insights.setUniqueVisitors(insightsMapper.countDistinctVisitors(userId, linkId, since));
        insights.setBrowsers(insightsMapper.breakdown(userId, linkId, "browser", since));
        insights.setOperatingSystems(insightsMapper.breakdown(userId, linkId, "os", since));
        insights.setDevices(insightsMapper.breakdown(userId, linkId, "device", since));
        insights.setSources(insightsMapper.breakdown(userId, linkId, "source", since));
        List<RecentVisit> recent = insightsMapper.recentVisits(userId, linkId, since, 20);
        String base = baseUrl.replaceAll("/+$", "");
        for (RecentVisit visit : recent) {
            visit.setShortUrl(base + "/s/" + visit.getShortCode());
        }
        insights.setRecentVisits(recent);
        return insights;
    }

    private boolean isActive(ShortLink link, LocalDateTime now) {
        return Boolean.TRUE.equals(link.getEnabled())
                && (link.getExpiresAt() == null || link.getExpiresAt().isAfter(now));
    }

    private List<DailyClicks> buildDaily(Long userId, Long linkId, int days) {
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(days - 1L);
        LocalDateTime since = startDate.atStartOfDay();

        Map<LocalDate, Long> counts = new HashMap<>();
        if (linkId == null) {
            for (DailyClickRow row : linkAccessMapper.countDailyByUser(userId, since)) {
                counts.put(row.getAccessDate(), row.getClicks());
            }
        } else {
            // 单条链接按天查询时直接复用总数查询所需的键范围，避免额外暴露跨用户数据。
            for (DailyClickRow row : linkAccessMapper.countDailyByLink(linkId, since)) {
                counts.put(row.getAccessDate(), row.getClicks());
            }
        }

        List<DailyClicks> daily = new ArrayList<>(days);
        for (int i = 0; i < days; i++) {
            LocalDate date = startDate.plusDays(i);
            daily.add(new DailyClicks(date.toString(), counts.getOrDefault(date, 0L)));
        }
        return daily;
    }

    private void validateDays(int days) {
        if (days < 1 || days > 90) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "统计天数需在 1–90 之间");
        }
    }
}
