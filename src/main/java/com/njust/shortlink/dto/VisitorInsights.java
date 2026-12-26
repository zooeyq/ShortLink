package com.njust.shortlink.dto;

import lombok.Data;

import java.util.List;

@Data
public class VisitorInsights {
    private Long clicksInRange;
    private Long uniqueVisitors;
    private List<BreakdownItem> browsers;
    private List<BreakdownItem> operatingSystems;
    private List<BreakdownItem> devices;
    private List<BreakdownItem> sources;
    private List<RecentVisit> recentVisits;
}
