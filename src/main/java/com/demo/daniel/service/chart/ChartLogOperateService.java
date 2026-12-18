package com.demo.daniel.service.chart;

import com.demo.daniel.model.entity.LogOperate;
import com.demo.daniel.model.vo.ChartVO;
import com.demo.daniel.repository.LogOperateRepository;
import com.demo.daniel.util.AppConstants;
import com.demo.daniel.util.ChartUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ChartLogOperateService {

    @Autowired
    private LogOperateRepository logOperateRepository;

    public ChartVO getDailyUserOperateCounts() {
        List<LogOperate> logOperates = logOperateRepository.findAll();

        Map<String, Map<String, Long>> dailyTypeCounts = logOperates.stream()
                .collect(Collectors.groupingBy(
                        logOperate -> logOperate.getCreateTime().format(DateTimeFormatter.ISO_LOCAL_DATE),
                        Collectors.groupingBy(logOperate -> logOperate.getType().name(),
                                Collectors.counting()
                        )
                ));

        List<String> dates = new ArrayList<>(dailyTypeCounts.keySet());
        Collections.sort(dates);

        Set<String> operationTypes = dailyTypeCounts.values().stream()
                .flatMap(typeMap -> typeMap.keySet().stream())
                .collect(Collectors.toSet());

        List<ChartVO.SeriesData> seriesDataList = new ArrayList<>();
        for (String operationType : operationTypes) {
            int[] data = new int[dates.size()];
            for (int i = 0; i < dates.size(); i++) {
                String date = dates.get(i);
                data[i] = dailyTypeCounts.getOrDefault(date, Collections.emptyMap())
                        .getOrDefault(operationType, 0L)
                        .intValue();
            }
            seriesDataList.add(ChartVO.SeriesData.builder()
                    .name(operationType)
                    .data(data)
                    .build());
        }

        String[] labels = dates.toArray(new String[0]);

        return ChartVO.builder()
                .title("每日系统操作类型统计")
                .type(AppConstants.BAR)
                .labels(labels)
                .series(seriesDataList)
                .build();
    }

    /**
     * 模块操作次数排行
     */
    public ChartVO getModuleOperateRank() {
        Map<String, Long> counts = logOperateRepository.findAll().stream()
                .map(LogOperate::getModule)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.groupingBy(module -> module, Collectors.counting()));

        return ChartUtils.rank("模块操作次数 TOP10", AppConstants.BAR_HORIZONTAL, counts, 10, "操作次数");
    }

    /**
     * 模块耗时对比:平均耗时与最大耗时,按平均耗时取前 10
     */
    public ChartVO getModuleDurationRank() {
        Map<String, List<Long>> durationByModule = logOperateRepository.findAll().stream()
                .filter(logOperate -> StringUtils.isNotBlank(logOperate.getModule()) && logOperate.getDuration() != null)
                .collect(Collectors.groupingBy(LogOperate::getModule,
                        Collectors.mapping(LogOperate::getDuration, Collectors.toList())));

        List<String> modules = durationByModule.entrySet().stream()
                .sorted(Comparator.comparingDouble((Map.Entry<String, List<Long>> entry) -> average(entry.getValue())).reversed())
                .limit(10)
                .map(Map.Entry::getKey)
                .toList();

        int[] averages = new int[modules.size()];
        int[] maximums = new int[modules.size()];
        for (int i = 0; i < modules.size(); i++) {
            List<Long> durations = durationByModule.get(modules.get(i));
            averages[i] = (int) Math.round(average(durations));
            maximums[i] = (int) durations.stream().mapToLong(Long::longValue).max().orElse(0L);
        }

        return ChartUtils.of("模块耗时 TOP10(毫秒)", AppConstants.BAR_HORIZONTAL,
                modules.toArray(new String[0]),
                ChartUtils.series("平均耗时", averages),
                ChartUtils.series("最大耗时", maximums));
    }

    private double average(List<Long> values) {
        return values.stream().mapToLong(Long::longValue).average().orElse(0D);
    }
}
