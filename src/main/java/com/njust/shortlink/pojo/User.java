package com.njust.shortlink.pojo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import lombok.ToString;

import java.time.LocalDateTime;

@Data
public class User {

    /** 用户主键，供业务数据关联使用。 */
    private Long id;

    /** 登录账号，唯一； */
    private String username;

    /** 密码哈希，不参与 JSON 序列化及日志字符串输出。 */
    @JsonIgnore
    @ToString.Exclude
    private String passwordHash;

    /** 展示昵称，允许重复。 */
    private String nickname;

    /** 账号状态：0 正常，1 禁用。 */
    private Integer status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updatedAt;
}
