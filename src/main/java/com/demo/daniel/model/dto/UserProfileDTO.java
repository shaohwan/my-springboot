package com.demo.daniel.model.dto;

import lombok.Data;

@Data
public class UserProfileDTO {

    private String username;

    private String realName;

    private String phone;

    private String email;

    private Integer gender;
}
