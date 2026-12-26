package com.njust.shortlink.dto;

import lombok.Data;

@Data
public class MoveLinkGroupRequest {
    /** null 表示移出分组。 */
    private Long groupId;
}
