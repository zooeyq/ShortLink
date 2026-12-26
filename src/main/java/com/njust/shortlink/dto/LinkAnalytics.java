package com.njust.shortlink.dto;

import java.util.List;

public record LinkAnalytics(long linkId,
                            long totalClicks,
                            long clicksInRange,
                            List<DailyClicks> daily) {
}
