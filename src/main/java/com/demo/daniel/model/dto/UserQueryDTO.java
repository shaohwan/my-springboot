package com.demo.daniel.model.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

@EqualsAndHashCode(callSuper = true)
@Data
public class UserQueryDTO extends PageQuery {

    private String username;

    private String email;

    private String phone;

    private Integer gender;

    // 按机构过滤,含该机构下的子机构
    private Long orgId;
}
