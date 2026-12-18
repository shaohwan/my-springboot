package com.demo.daniel.service.chart;

import com.demo.daniel.model.entity.LogLogin;
import com.demo.daniel.model.vo.ChartVO;
import com.demo.daniel.repository.LogLoginRepository;
import com.demo.daniel.util.AppConstants;
import com.demo.daniel.util.ChartUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ChartLogLoginService {

    @Autowired
    private LogLoginRepository logLoginRepository;

    public ChartVO getDailyUserLoginCounts() {
        List<LogLogin> logLogins = logLoginRepository.findAll();

        Map<String, Map<String, Long>> dailyUserCounts = logLogins.stream()
                .collect(Collectors.groupingBy(
                        logLogin -> logLogin.getCreateTime().format(DateTimeFormatter.ISO_LOCAL_DATE),
                        Collectors.groupingBy(LogLogin::getUsername,
                                Collectors.counting()
                        )
                ));

        List<String> dates = new ArrayList<>(dailyUserCounts.keySet());
        Collections.sort(dates);

        Set<String> usernames = dailyUserCounts.values().stream()
                .flatMap(m -> m.keySet().stream())
                .collect(Collectors.toSet());

        List<ChartVO.SeriesData> seriesDataList = new ArrayList<>();
        for (String username : usernames) {
            int[] data = new int[dates.size()];
            for (int i = 0; i < dates.size(); i++) {
                String date = dates.get(i);
                data[i] = dailyUserCounts.getOrDefault(date, Collections.emptyMap())
                        .getOrDefault(username, 0L)
                        .intValue();
            }
            seriesDataList.add(ChartVO.SeriesData.builder()
                    .name(username)
                    .data(data)
                    .build());
        }

        String[] labels = dates.toArray(new String[0]);

        return ChartVO.builder()
                .title("每日用户登录次数统计")
                .type(AppConstants.BAR)
                .labels(labels)
                .series(seriesDataList)
                .build();
    }

    /**
     * 登录来源地区分布
     */
    public ChartVO getAddressDistribution() {
        Map<String, Long> counts = logLoginRepository.findAll().stream()
                .map(logLogin -> shortAddress(logLogin.getAddress()))
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.groupingBy(address -> address, Collectors.counting()));

        return ChartUtils.rank("登录来源地区 TOP10", AppConstants.ROSE, counts, 10, "登录次数");
    }

    /**
     * 24 小时登录分布,用来看活跃时段
     */
    public ChartVO getHourlyLoginDistribution() {
        Map<Integer, Long> counts = logLoginRepository.findAll().stream()
                .filter(logLogin -> logLogin.getCreateTime() != null)
                .collect(Collectors.groupingBy(logLogin -> logLogin.getCreateTime().getHour(), Collectors.counting()));

        String[] labels = new String[24];
        int[] data = new int[24];
        for (int hour = 0; hour < 24; hour++) {
            labels[hour] = String.format("%02d:00", hour);
            data[hour] = counts.getOrDefault(hour, 0L).intValue();
        }

        return ChartUtils.of("登录时段分布", AppConstants.LINE, labels, ChartUtils.series("登录次数", data));
    }

    /**
     * ip2region 返回的是 国家|区域|省份|城市|ISP,直接当标签太长,优先取城市再省份
     */
    private String shortAddress(String address) {
        if (StringUtils.isBlank(address) || !address.contains("|")) {
            return address;
        }
        String[] parts = address.split("\\|");
        for (int index = 3; index >= 0; index--) {
            if (index < parts.length && StringUtils.isNotBlank(parts[index]) && !"0".equals(parts[index])) {
                return parts[index];
            }
        }
        return "未知";
    }
}
