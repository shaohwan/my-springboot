package com.demo.daniel.controller;

import com.demo.daniel.convert.ScheduleJobLogConvert;
import com.demo.daniel.model.ApiResponse;
import com.demo.daniel.model.dto.ScheduleJobLogQueryDTO;
import com.demo.daniel.model.entity.ScheduleJobLog;
import com.demo.daniel.model.vo.ScheduleJobLogVO;
import com.demo.daniel.service.ScheduleJobLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "任务日志", description = "定时任务执行记录")
@RestController
@RequestMapping("/api/schedule/log")
public class ScheduleJobLogController {

    @Autowired
    private ScheduleJobLogService scheduleJobLogService;

    @Operation(summary = "分页查询任务执行日志")
    @GetMapping
    @PreAuthorize("hasAuthority('job:log:search')")
    public ApiResponse<Page<ScheduleJobLogVO>> getLogs(@ModelAttribute ScheduleJobLogQueryDTO request) {
        Page<ScheduleJobLogVO> logs = scheduleJobLogService.getLogs(request).map(ScheduleJobLogConvert::convertToVO);
        return ApiResponse.ok(logs);
    }

    @Operation(summary = "查询单条任务日志")
    @GetMapping("/{id}")
    // @PreAuthorize("hasAuthority('job:log:view')")
    public ApiResponse<ScheduleJobLogVO> getLog(@PathVariable("id") Long id) {
        ScheduleJobLog log = scheduleJobLogService.getLog(id);
        return ApiResponse.ok(ScheduleJobLogConvert.convertToVO(log));
    }
}
