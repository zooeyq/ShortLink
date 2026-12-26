package com.njust.shortlink.mapper;

import com.njust.shortlink.pojo.DailyClickRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface LinkAccessMapper {
    int insert(@Param("linkId") Long linkId,
               @Param("accessedAt") LocalDateTime accessedAt,
               @Param("referrer") String referrer,
               @Param("userAgent") String userAgent);

    long countByLinkId(@Param("linkId") Long linkId);

    List<DailyClickRow> countDailyByUser(@Param("userId") Long userId, @Param("since") LocalDateTime since);

    List<DailyClickRow> countDailyByLink(@Param("linkId") Long linkId, @Param("since") LocalDateTime since);
}
