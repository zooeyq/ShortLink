package com.njust.shortlink.mapper;

import com.njust.shortlink.dto.ClickEvent;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ClickBatchMapper {
    int insertBatch(@Param("events") List<ClickEvent> events);
}
