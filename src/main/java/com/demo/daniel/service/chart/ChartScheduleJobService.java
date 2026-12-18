package com.demo.daniel.service.chart;

import com.demo.daniel.model.entity.ScheduleJobLog;
import com.demo.daniel.model.entity.ScheduleStatus;
import com.demo.daniel.model.vo.ChartVO;
import com.demo.daniel.repository.ScheduleJobLogRepository;
import com.demo.daniel.util.AppConstants;
import com.demo.daniel.util.ChartUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ChartScheduleJobService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    @Autowired
    private ScheduleJobLogRepository scheduleJobLogRepository;

    /**
     * 任务执行成功率,执行日志里 PAUSE 代表这一轮跑挂了
     */
    @Transactional(readOnly = true)
    public ChartVO getSuccessRate() {
        List<ScheduleJobLog> logs = scheduleJobLogRepository.findAll();
        long total = logs.size();
        long success = logs.stream().filter(item -> item.getStatus() == ScheduleStatus.NORMAL).count();
        int rate = total == 0 ? 0 : (int) Math.round(success * 100.0 / total);

        return ChartUtils.of("定时任务执行成功率", AppConstants.GAUGE, new String[]{"成功率"},
                ChartUtils.series("成功率", new int[]{rate}));
    }

    /**
     * 近 14 天任务执行结果,成功与失败堆叠,能同时看出总量和健康度
     */
    @Transactional(readOnly = true)
    public ChartVO getDailyExecuteResult() {
        Map<String, List<ScheduleJobLog>> byDate = scheduleJobLogRepository.findAll().stream()
                .filter(jobLog -> jobLog.getCreateTime() != null)
                .collect(Collectors.groupingBy(jobLog -> jobLog.getCreateTime().toLocalDate().format(DATE)));

        List<String> dates = new ArrayList<>();
        for (LocalDate cursor = LocalDate.now().minusDays(13); !cursor.isAfter(LocalDate.now()); cursor = cursor.plusDays(1)) {
            dates.add(cursor.format(DATE));
        }

        int[] success = new int[dates.size()];
        int[] failure = new int[dates.size()];
        for (int i = 0; i < dates.size(); i++) {
            List<ScheduleJobLog> logs = byDate.getOrDefault(dates.get(i), List.of());
            success[i] = (int) logs.stream().filter(item -> item.getStatus() == ScheduleStatus.NORMAL).count();
            failure[i] = logs.size() - success[i];
        }

        return ChartUtils.of("近 14 天任务执行结果", AppConstants.BAR, dates.toArray(new String[0]),
                ChartUtils.series("成功", success), ChartUtils.series("失败", failure));
    }
}
