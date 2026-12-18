package com.demo.daniel.util;

import com.demo.daniel.model.vo.ChartVO;
import lombok.experimental.UtilityClass;

import java.util.List;
import java.util.Map;

/**
 * 图表数据组装:排行类图表结构一致,收在这里避免每个统计服务重写一遍
 */
@UtilityClass
public class ChartUtils {

    /**
     * 单系列排行图,按值倒序取前 top 项
     */
    public static ChartVO rank(String title, String type, Map<String, Long> counts, int top, String seriesName) {
        List<Map.Entry<String, Long>> entries = topEntries(counts, top);
        return ChartVO.builder()
                .title(title)
                .type(type)
                .labels(labels(entries))
                .series(List.of(series(seriesName, entries.stream()
                        .mapToInt(entry -> entry.getValue().intValue())
                        .toArray())))
                .build();
    }

    /**
     * 多系列图表,调用方自己算好每个系列的数值数组,顺序与 labels 对齐
     */
    public static ChartVO of(String title, String type, String[] labels, ChartVO.SeriesData... series) {
        return ChartVO.builder()
                .title(title)
                .type(type)
                .labels(labels)
                .series(List.of(series))
                .build();
    }

    public static ChartVO.SeriesData series(String name, int[] data) {
        return ChartVO.SeriesData.builder().name(name).data(data).build();
    }

    public static List<Map.Entry<String, Long>> topEntries(Map<String, Long> counts, int top) {
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(top)
                .toList();
    }

    public static String[] labels(List<Map.Entry<String, Long>> entries) {
        return entries.stream().map(Map.Entry::getKey).toArray(String[]::new);
    }
}
