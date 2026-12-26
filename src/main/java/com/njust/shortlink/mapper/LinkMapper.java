package com.njust.shortlink.mapper;

import com.njust.shortlink.pojo.ShortLink;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface LinkMapper {
    int insert(ShortLink shortLink);

    ShortLink selectByShortCode(@Param("shortCode") String shortCode);

    List<ShortLink> selectAll(@Param("userId") Long userId);

    ShortLink selectById(@Param("id") Long id, @Param("userId") Long userId);

    int updateEnabled(@Param("id") Long id, @Param("enabled") boolean enabled, @Param("userId") Long userId);

    int deleteById(@Param("id") Long id, @Param("userId") Long userId);
}
