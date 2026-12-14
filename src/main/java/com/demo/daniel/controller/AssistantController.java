package com.demo.daniel.controller;

import com.demo.daniel.model.ApiResponse;
import com.demo.daniel.model.dto.ChatAppendRequest;
import com.demo.daniel.model.dto.ChatRequest;
import com.demo.daniel.model.vo.ChatMessageVO;
import com.demo.daniel.service.AssistantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.util.List;

@Tag(name = "AI 助手", description = "大模型流式对话与会话记录")
@RestController
@RequestMapping("/api/ai")
public class AssistantController {

    private static final String DONE = "[DONE]";

    @Autowired
    private AssistantService assistantService;

    @Operation(summary = "流式对话(SSE)")
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> stream(@RequestBody ChatRequest request) {
        if (request == null || StringUtils.isBlank(request.getUsername())) {
            return Flux.just("错误:username 不能为空", DONE);
        }
        if (StringUtils.isBlank(request.getSessionId())) {
            return Flux.just("错误:sessionId 不能为空", DONE);
        }
        if (StringUtils.isBlank(request.getMessage())) {
            return Flux.just("错误:消息不能为空", DONE);
        }
        return assistantService.chat(request.getUsername(), request.getSessionId(), request.getMessage())
                .concatWith(Flux.just(DONE));
    }

    @Operation(summary = "查询会话历史消息")
    @GetMapping("/history")
    public ApiResponse<List<ChatMessageVO>> history(@RequestParam String username,
                                                    @RequestParam String sessionId) {
        if (StringUtils.isBlank(username) || StringUtils.isBlank(sessionId)) {
            return ApiResponse.error("username 和 sessionId 不能为空");
        }
        return ApiResponse.ok(assistantService.history(username, sessionId));
    }

    @Operation(summary = "补写被中断的一轮对话")
    @PostMapping("/append")
    public ApiResponse<Void> append(@RequestBody ChatAppendRequest request) {
        if (request == null || StringUtils.isBlank(request.getUsername())
                || StringUtils.isBlank(request.getSessionId())) {
            return ApiResponse.error("username 和 sessionId 不能为空");
        }
        assistantService.appendInterruptedTurn(request.getUsername(), request.getSessionId(),
                request.getUserMessage(), request.getAssistantMessage());
        return ApiResponse.ok();
    }

    @Operation(summary = "删除会话")
    @DeleteMapping("/session")
    public ApiResponse<Void> deleteSession(@RequestParam String username,
                                           @RequestParam List<String> sessionId) {
        if (StringUtils.isBlank(username) || sessionId == null || sessionId.isEmpty()) {
            return ApiResponse.error("username 和 sessionId 不能为空");
        }
        assistantService.clearSessions(username, sessionId);
        return ApiResponse.ok();
    }
}
