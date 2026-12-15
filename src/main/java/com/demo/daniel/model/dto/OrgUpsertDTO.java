package com.demo.daniel.model.dto;

import lombok.Data;

@Data
public class OrgUpsertDTO {

    private Long id;

    private String name;

    private Long parentId;

    private Long leaderId;

    private Integer orderNum;
}
