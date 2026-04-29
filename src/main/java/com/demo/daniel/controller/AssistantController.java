package com.demo.daniel.controller;

import com.demo.daniel.model.dto.ChatRequest;
import com.demo.daniel.service.StreamingAssistant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api/ai")
public class AssistantController {

    @Autowired
    private StreamingAssistant streamingAssistant;

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> streamingAssistant(@RequestBody ChatRequest request) {
        if (request.getUserId() == null || request.getUserId().trim().isEmpty()) {
            return Flux.just("错误：userId 不能为空");
        }
        if (request.getSessionId() == null || request.getSessionId().trim().isEmpty()) {
            return Flux.just("错误：sessionId 不能为空");
        }
        if (request.getMessage() == null || request.getMessage().trim().isEmpty()) {
            return Flux.just("错误：消息不能为空");
        }

        String memoryId = request.getUserId() + ":" + request.getSessionId();

        return streamingAssistant.chat(memoryId, request.getMessage())
                .doOnNext(text -> System.out.println("AI 服务返回原始文本: '" + text + "'"))
                .concatWith(Flux.just("[DONE]"))
                .doOnError(e -> System.out.println("发生错误: " + e.getMessage()))
                .onErrorResume(e -> Flux.just("系统错误: " + e.getMessage()));
    }
}
