package com.demo.daniel.model.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

@EqualsAndHashCode(callSuper = true)
@Data
public class MailLogQueryDTO extends PageQuery {

    private String username;

    private String toAddresses;

    private String subject;

    private Integer status;
}
