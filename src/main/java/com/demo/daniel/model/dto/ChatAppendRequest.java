package com.demo.daniel.model.dto;

import lombok.Data;

@Data
public class ChatAppendRequest {

    private String username;

    private String sessionId;

    private String userMessage;

    private String assistantMessage;
}
