package com.demo.daniel.model.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

@EqualsAndHashCode(callSuper = true)
@Data
public class OnlineUserQueryDTO extends PageQuery {

    /**
     * 同时匹配登录名和姓名
     */
    private String keyword;
}
