package com.demo.daniel.controller;

import com.demo.daniel.model.ApiResponse;
import com.demo.daniel.model.ErrorCode;
import com.demo.daniel.model.dto.LoginRequest;
import com.demo.daniel.model.dto.LogoutRequest;
import com.demo.daniel.model.dto.RefreshRequest;
import com.demo.daniel.model.vo.LoginVO;
import com.demo.daniel.model.vo.RefreshVO;
import com.demo.daniel.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "登录认证", description = "登录、登出与令牌刷新")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private AuthService authService;

    @Operation(summary = "账号登录")
    @PostMapping("/login")
    public ApiResponse<LoginVO> login(@RequestBody LoginRequest request) {
        LoginVO loginVO = authService.login(request);
        return ApiResponse.ok(loginVO);
    }

    @Operation(summary = "退出登录")
    @PostMapping("/logout")
    public ApiResponse<Void> logout(@RequestBody LogoutRequest request) {
        authService.logout(request);
        return ApiResponse.ok();
    }

    @Operation(summary = "刷新访问令牌")
    @PostMapping("/refresh")
    public ApiResponse<RefreshVO> refreshToken(@RequestBody RefreshRequest request) {
        try {
            RefreshVO refreshVO = authService.refreshToken(request);
            return ApiResponse.ok(refreshVO);
        } catch (Exception e) {
            return ApiResponse.error(ErrorCode.UNAUTHORIZED.getCode(), e.getLocalizedMessage());
        }
    }
}
