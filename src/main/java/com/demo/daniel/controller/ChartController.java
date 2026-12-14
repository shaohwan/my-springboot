package com.demo.daniel.controller;

import com.demo.daniel.model.ApiResponse;
import com.demo.daniel.model.vo.ChartVO;
import com.demo.daniel.service.chart.ChartLogLoginService;
import com.demo.daniel.service.chart.ChartLogOperateService;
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

    @Operation(summary = "按图表 ID 获取统计数据")
    @GetMapping
    public ApiResponse<ChartVO> getChart(@RequestParam("chartId") int chartId) {
        ChartVO chart = switch (chartId) {
            case 1 -> chartLogOperateService.getDailyUserOperateCounts();
            case 2 -> chartLogLoginService.getDailyUserLoginCounts();
            default ->
                // empty data
                    ChartVO.builder().title("").type("").labels(new String[]{}).series(List.of()).build();
        };
        return ApiResponse.ok(chart);
    }
}
