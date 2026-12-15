package com.demo.daniel.model.vo;

import lombok.Data;

import java.util.List;

@Data
public class OrgVO {

    private Long id;

    private String name;

    private Long parentId;

    private String parentName;

    private Long leaderId;

    private String leaderName;

    private Integer orderNum;

    private List<OrgVO> children;
}
