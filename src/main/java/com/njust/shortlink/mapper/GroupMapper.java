package com.njust.shortlink.mapper;

import com.njust.shortlink.pojo.LinkGroup;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface GroupMapper {
    List<LinkGroup> selectAllByUser(@Param("userId") Long userId);

    LinkGroup selectById(@Param("id") Long id, @Param("userId") Long userId);

    LinkGroup selectByName(@Param("userId") Long userId, @Param("name") String name);

    Integer selectMaxSortOrder(@Param("userId") Long userId);

    int insert(LinkGroup group);

    int rename(@Param("id") Long id, @Param("userId") Long userId, @Param("name") String name);

    int updateOrder(@Param("id") Long id, @Param("userId") Long userId,
                    @Param("sortOrder") int sortOrder);

    int delete(@Param("id") Long id, @Param("userId") Long userId);
}
