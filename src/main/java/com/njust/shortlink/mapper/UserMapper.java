package com.njust.shortlink.mapper;

import com.njust.shortlink.pojo.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserMapper {

    @Select("SELECT id FROM app_user WHERE username = #{username} AND status = 0")
    Long selectActiveIdByUsername(@Param("username") String username);

    @Select("""
            SELECT id, username, password_hash, nickname, status
            FROM app_user
            WHERE username = #{username}
    """)
    User selectForLogin(@Param("username") String username);
}