package com.demo.daniel.controller;

import com.demo.daniel.annotation.OperateLog;
import com.demo.daniel.convert.MailLogConvert;
import com.demo.daniel.model.ApiResponse;
import com.demo.daniel.model.dto.MailLogQueryDTO;
import com.demo.daniel.model.dto.MailSendDTO;
import com.demo.daniel.model.entity.LogOperateType;
import com.demo.daniel.model.vo.MailLogVO;
import com.demo.daniel.service.MailService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "邮件管理", description = "邮件发送与发送记录查询")
@RestController
@RequestMapping("/api/mail")
public class MailController {

    @Autowired
    private MailService mailService;

    @Operation(summary = "发送邮件")
    @PostMapping("/send")
    @PreAuthorize("hasAuthority('mail:send')")
    @OperateLog(module = "邮件管理", name = "发送邮件", type = LogOperateType.OTHER)
    public ApiResponse<MailLogVO> send(@RequestBody MailSendDTO request) {
        return ApiResponse.ok(MailLogConvert.convertToVO(mailService.send(request)));
    }

    @Operation(summary = "分页查询发送记录")
    @GetMapping("/logs")
    @PreAuthorize("hasAuthority('mail:search')")
    public ApiResponse<Page<MailLogVO>> getLogs(@ModelAttribute MailLogQueryDTO request) {
        Page<MailLogVO> logs = mailService.getLogs(request).map(MailLogConvert::convertToVO);
        return ApiResponse.ok(logs);
    }

    @Operation(summary = "查询发送记录详情")
    @GetMapping("/logs/{id}")
    @PreAuthorize("hasAuthority('mail:view')")
    public ApiResponse<MailLogVO> getLog(@PathVariable Long id) {
        return ApiResponse.ok(MailLogConvert.convertToVO(mailService.getLog(id)));
    }

    @Operation(summary = "批量删除发送记录")
    @DeleteMapping("/logs")
    @PreAuthorize("hasAuthority('mail:delete')")
    @OperateLog(module = "邮件管理", name = "删除发送记录", type = LogOperateType.DELETE)
    public ApiResponse<Void> deleteLogs(@RequestBody List<Long> ids) {
        mailService.deleteLogs(ids);
        return ApiResponse.ok();
    }
}
