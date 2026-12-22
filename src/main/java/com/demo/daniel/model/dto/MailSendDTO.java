package com.demo.daniel.model.dto;

import lombok.Data;

import java.util.List;

@Data
public class MailSendDTO {

    /**
     * 收件人,前端填多个
     */
    private List<String> to;

    private List<String> cc;

    private String subject;

    private String content;

    /**
     * true 时正文按 HTML 渲染
     */
    private Boolean html;
}
