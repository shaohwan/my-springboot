package com.demo.daniel.controller;

import com.demo.daniel.annotation.OperateLog;
import com.demo.daniel.model.ApiResponse;
import com.demo.daniel.model.dto.OnlineUserQueryDTO;
import com.demo.daniel.model.entity.LogOperateType;
import com.demo.daniel.model.vo.OnlineUserVO;
import com.demo.daniel.service.OnlineUserService;
import com.demo.daniel.util.AppConstants;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "在线用户", description = "当前在线会话查询与强制下线")
@RestController
@RequestMapping("/api/monitor/online")
public class OnlineUserController {

    @Autowired
    private OnlineUserService onlineUserService;

    @Operation(summary = "分页查询在线用户")
    @GetMapping
    @PreAuthorize("hasAuthority('monitor:online:all')")
    public ApiResponse<Page<OnlineUserVO>> getOnlineUsers(@ModelAttribute OnlineUserQueryDTO request) {
        return ApiResponse.ok(onlineUserService.getOnlineUsers(request));
    }

    @Operation(summary = "批量强制下线")
    @DeleteMapping
    @PreAuthorize("hasAuthority('monitor:online:force-logout')")
    @OperateLog(module = "在线用户", name = "强制下线", type = LogOperateType.OTHER)
    public ApiResponse<Void> forceLogout(@RequestBody List<String> sessionIds, HttpServletRequest request) {
        Object currentSessionId = request.getAttribute(AppConstants.SESSION_ID_ATTR);
        onlineUserService.forceLogout(sessionIds, currentSessionId instanceof String value ? value : null);
        return ApiResponse.ok();
    }
}
