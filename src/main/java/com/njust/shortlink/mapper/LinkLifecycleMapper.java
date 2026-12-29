package com.njust.shortlink.mapper;

import com.njust.shortlink.pojo.ShortLink;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 回收站与批量管理相关 SQL，独立于原有的 LinkMapper 以保持单测兼容。
 */
@Mapper
public interface LinkLifecycleMapper {
    int softDelete(@Param("id") Long id, @Param("userId") Long userId,
                   @Param("deletedAt") LocalDateTime deletedAt);

    List<ShortLink> selectDeleted(@Param("userId") Long userId);

    ShortLink selectDeletedById(@Param("id") Long id, @Param("userId") Long userId);

    int restore(@Param("id") Long id, @Param("userId") Long userId);

    int purge(@Param("id") Long id, @Param("userId") Long userId);

    int purgeAllDeleted(@Param("userId") Long userId);

    int updateRemark(@Param("id") Long id, @Param("remark") String remark, @Param("userId") Long userId);

    int updateGroup(@Param("id") Long id, @Param("userId") Long userId,
                    @Param("groupId") Long groupId);

    int clearGroup(@Param("groupId") Long groupId, @Param("userId") Long userId);

    List<String> selectActiveShortCodes();
}
