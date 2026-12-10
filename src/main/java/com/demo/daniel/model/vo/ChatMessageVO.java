package com.demo.daniel.model.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ChatMessageVO {

    private String role;

    private String content;
}
