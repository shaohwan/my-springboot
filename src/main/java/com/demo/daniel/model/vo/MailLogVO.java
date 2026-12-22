package com.demo.daniel.model.vo;

import com.demo.daniel.model.entity.LogStatus;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class MailLogVO {

    private Long id;

    private String toAddresses;

    private String ccAddresses;

    private String subject;

    private String content;

    private Boolean html;

    private LogStatus status;

    private String errorMessage;

    private Long duration;

    private String username;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;
}
