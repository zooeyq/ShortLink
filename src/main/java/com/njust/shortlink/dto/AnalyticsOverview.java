package com.njust.shortlink.dto;

import java.util.List;

public record AnalyticsOverview(long totalLinks,
                                long activeLinks,
                                long totalClicks,
                                long clicksInRange,
                                List<DailyClicks> daily) {
}
