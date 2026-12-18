package com.demo.daniel.service.chart;

import com.demo.daniel.model.entity.User;
import com.demo.daniel.model.vo.ChartVO;
import com.demo.daniel.repository.UserRepository;
import com.demo.daniel.util.AppConstants;
import com.demo.daniel.util.ChartUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ChartUserService {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy-MM");

    // 实体里用 0/1/2 存性别
    private static final Map<Integer, String> GENDERS = Map.of(0, "男", 1, "女", 2, "未知");

    @Autowired
    private UserRepository userRepository;

    /**
     * 机构人员分布,没挂机构的单独归一组
     */
    @Transactional(readOnly = true)
    public ChartVO getOrgUserDistribution() {
        Map<String, Long> counts = userRepository.findAll().stream()
                .collect(Collectors.groupingBy(
                        user -> user.getOrg() == null ? "未分配" : user.getOrg().getName(),
                        Collectors.counting()));

        return ChartUtils.rank("机构人员分布", AppConstants.PIE, counts, 12, "人数");
    }

    /**
     * 近 12 个月新增用户,空月补 0 以免横轴跳格
     */
    @Transactional(readOnly = true)
    public ChartVO getMonthlyUserGrowth() {
        Map<String, Long> counts = userRepository.findAll().stream()
                .filter(user -> user.getCreateTime() != null)
                .collect(Collectors.groupingBy(
                        user -> user.getCreateTime().format(MONTH), Collectors.counting()));

        List<String> months = new ArrayList<>();
        for (YearMonth cursor = YearMonth.now().minusMonths(11); !cursor.isAfter(YearMonth.now()); cursor = cursor.plusMonths(1)) {
            months.add(cursor.format(MONTH));
        }

        int[] data = months.stream().mapToInt(month -> counts.getOrDefault(month, 0L).intValue()).toArray();

        return ChartUtils.of("近 12 个月新增用户", AppConstants.BAR,
                months.toArray(new String[0]), ChartUtils.series("新增用户", data));
    }

    /**
     * 用户性别构成,没填的归到未填
     */
    @Transactional(readOnly = true)
    public ChartVO getGenderDistribution() {
        Map<String, Long> counts = userRepository.findAll().stream()
                .collect(Collectors.groupingBy(this::genderName, Collectors.counting()));

        return ChartUtils.rank("用户性别构成", AppConstants.PIE, counts, 6, "人数");
    }

    private String genderName(User user) {
        return user.getGender() == null ? "未填" : GENDERS.getOrDefault(user.getGender(), "未填");
    }
}
