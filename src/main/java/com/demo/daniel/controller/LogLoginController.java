package com.demo.daniel.controller;

import com.demo.daniel.annotation.OperateLog;
import com.demo.daniel.convert.LogLoginConvert;
import com.demo.daniel.model.ApiResponse;
import com.demo.daniel.model.dto.LogLoginQueryDTO;
import com.demo.daniel.model.entity.LogOperateType;
import com.demo.daniel.model.vo.LogLoginVO;
import com.demo.daniel.service.LogLoginService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "登录日志", description = "登录成败记录与导出")
@RestController
@RequestMapping("/api/log/login")
public class LogLoginController {

    @Autowired
    private LogLoginService logLoginService;

    @Operation(summary = "分页查询登录日志")
    @GetMapping
    // @PreAuthorize("hasAuthority('log:login:search')")
    public ApiResponse<Page<LogLoginVO>> getLogs(@ModelAttribute LogLoginQueryDTO request) {
        Page<LogLoginVO> logs = logLoginService.getLogs(request).map(LogLoginConvert::convertToVO);
        return ApiResponse.ok(logs);
    }

    @Operation(summary = "导出登录日志")
    @GetMapping("/export")
    @PreAuthorize("hasAuthority('log:login:export')")
    @OperateLog(module = "操作日志", name = "导出", type = LogOperateType.OTHER)
    public void exportLogs() {
        logLoginService.exportLogs();
    }
}
