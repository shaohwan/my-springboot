package com.demo.daniel.model.dto;

import lombok.Data;

import java.util.List;

@Data
public class UserUpsertDTO {

    private Long id;

    private String username;

    private String password;

    private String realName;

    private String email;

    private String phone;

    private String avatar;

    private Integer gender;

    private Boolean enabled;

    private Long orgId;

    private List<Long> roleIds;

    private List<Long> positionIds;
}
