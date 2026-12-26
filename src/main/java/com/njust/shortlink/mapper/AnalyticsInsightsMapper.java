package com.njust.shortlink.mapper;

import com.njust.shortlink.dto.BreakdownItem;
import com.njust.shortlink.dto.RecentVisit;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface AnalyticsInsightsMapper {
    long countDistinctVisitors(@Param("userId") Long userId, @Param("linkId") Long linkId,
                               @Param("since") LocalDateTime since);

    List<BreakdownItem> breakdown(@Param("userId") Long userId, @Param("linkId") Long linkId,
                                  @Param("dimension") String dimension, @Param("since") LocalDateTime since);

    List<RecentVisit> recentVisits(@Param("userId") Long userId, @Param("linkId") Long linkId,
                                   @Param("since") LocalDateTime since, @Param("limit") int limit);
}
