package com.demo.daniel.controller;

import com.demo.daniel.annotation.OperateLog;
import com.demo.daniel.convert.UserConvert;
import com.demo.daniel.model.ApiResponse;
import com.demo.daniel.model.dto.*;
import com.demo.daniel.model.entity.LogOperateType;
import com.demo.daniel.model.entity.User;
import com.demo.daniel.model.vo.UserVO;
import com.demo.daniel.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "用户管理", description = "用户的增删改查、密码与个性化设置")
@RestController
@RequestMapping("/api/user")
public class UserController {

    @Autowired
    private UserService userService;

    @Operation(summary = "分页查询用户列表")
    @GetMapping
    // @PreAuthorize("hasAuthority('user:search')")
    public ApiResponse<Page<UserVO>> getUsers(@ModelAttribute UserQueryDTO request) {
        Page<UserVO> users = userService.getUsers(request).map(UserConvert::convertToVO);
        return ApiResponse.ok(users);
    }

    @Operation(summary = "查询单个用户")
    @GetMapping("/{id}")
    public ApiResponse<UserVO> getUser(@PathVariable Long id) {
        User user = userService.getUser(id);
        return ApiResponse.ok(UserConvert.convertToVO(user));
    }

    @Operation(summary = "按用户名查询用户详情")
    @GetMapping("/profile")
    public ApiResponse<UserVO> getProfile(@RequestParam String username) {
        User user = userService.getProfile(username);
        return ApiResponse.ok(UserConvert.convertToVO(user));
    }

    @Operation(summary = "新增用户")
    @PostMapping
    @PreAuthorize("hasAuthority('user:add')")
    @OperateLog(module = "用户管理", name = "新增用户", type = LogOperateType.ADD)
    public ApiResponse<Void> createUser(@RequestBody UserUpsertDTO request) {
        userService.upsertUser(request);
        return ApiResponse.ok();
    }

    @Operation(summary = "编辑用户")
    @PutMapping
    @PreAuthorize("hasAuthority('user:edit')")
    @OperateLog(module = "用户管理", name = "编辑用户", type = LogOperateType.EDIT)
    public ApiResponse<Void> updateUser(@RequestBody UserUpsertDTO request) {
        userService.upsertUser(request);
        return ApiResponse.ok();
    }

    @Operation(summary = "批量删除用户")
    @DeleteMapping
    @PreAuthorize("hasAuthority('user:delete')")
    @OperateLog(module = "用户管理", name = "删除用户(们)", type = LogOperateType.DELETE)
    public ApiResponse<Void> deleteUsers(@RequestBody List<Long> ids) {
        userService.deleteUsers(ids);
        return ApiResponse.ok();
    }

    @Operation(summary = "修改当前用户密码")
    @PutMapping("/password")
    @OperateLog(module = "用户管理", name = "修改密码", type = LogOperateType.EDIT)
    public ApiResponse<Void> updatePassword(@RequestBody UpdatePasswordDTO request) {
        userService.updatePassword(request);
        return ApiResponse.ok();
    }

    @Operation(summary = "修改当前用户个人信息")
    @PutMapping("/profile")
    @OperateLog(module = "用户管理", name = "修改个人信息", type = LogOperateType.EDIT)
    public ApiResponse<Void> updateProfile(@RequestBody UserProfileDTO request) {
        userService.updateProfile(request);
        return ApiResponse.ok();
    }

    @Operation(summary = "保存当前用户手写签名")
    @PutMapping("/signature")
    @OperateLog(module = "用户管理", name = "保存个人签名", type = LogOperateType.EDIT)
    public ApiResponse<Void> updateSignature(@RequestBody UserSignatureDTO request) {
        userService.updateSignature(request);
        return ApiResponse.ok();
    }

    @Operation(summary = "获取当前用户界面设置")
    @GetMapping("/settings")
    public ApiResponse<String> getSettings() {
        return ApiResponse.ok(userService.getSettings());
    }

    @Operation(summary = "保存当前用户界面设置")
    @PutMapping("/settings")
    public ApiResponse<Void> updateSettings(@RequestBody UserSettingsDTO request) {
        userService.updateSettings(request.getSettings());
        return ApiResponse.ok();
    }

    @Operation(summary = "导出用户列表")
    @GetMapping("/export")
    @PreAuthorize("hasAuthority('user:export')")
    @OperateLog(module = "用户管理", name = "导出", type = LogOperateType.OTHER)
    public void exportUsers() {
        userService.exportUsers();
    }
}
