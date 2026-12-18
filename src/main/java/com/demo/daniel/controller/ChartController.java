package com.demo.daniel.controller;

import com.demo.daniel.model.ApiResponse;
import com.demo.daniel.model.vo.ChartVO;
import com.demo.daniel.service.chart.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "数据图表", description = "首页统计图表数据")
@RestController
@RequestMapping("/api/chart")
public class ChartController {

    @Autowired
    private ChartLogOperateService chartLogOperateService;
    @Autowired
    private ChartLogLoginService chartLogLoginService;
    @Autowired
    private ChartUserService chartUserService;
    @Autowired
    private ChartAttachmentService chartAttachmentService;
    @Autowired
    private ChartScheduleJobService chartScheduleJobService;

    @Operation(summary = "按图表 ID 获取统计数据")
    @GetMapping
    public ApiResponse<ChartVO> getChart(@RequestParam("chartId") int chartId) {
        // 图表编号与前端卡片一一对应,新增图表往后追加,别复用旧编号
        ChartVO chart = switch (chartId) {
            case 1 -> chartLogOperateService.getDailyUserOperateCounts();
            case 2 -> chartLogLoginService.getDailyUserLoginCounts();
            case 3 -> chartLogOperateService.getModuleOperateRank();
            case 4 -> chartLogOperateService.getModuleDurationRank();
            case 5 -> chartLogLoginService.getAddressDistribution();
            case 6 -> chartLogLoginService.getHourlyLoginDistribution();
            case 7 -> chartUserService.getOrgUserDistribution();
            case 8 -> chartUserService.getMonthlyUserGrowth();
            case 9 -> chartAttachmentService.getPlatformStats();
            case 10 -> chartScheduleJobService.getSuccessRate();
            case 11 -> chartScheduleJobService.getDailyExecuteResult();
            case 12 -> chartUserService.getGenderDistribution();
            default ->
                // empty data
                    ChartVO.builder().title("").type("").labels(new String[]{}).series(List.of()).build();
        };
        return ApiResponse.ok(chart);
    }
}
