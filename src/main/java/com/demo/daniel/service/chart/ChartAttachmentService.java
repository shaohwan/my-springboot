package com.demo.daniel.service.chart;

import com.demo.daniel.model.entity.Attachment;
import com.demo.daniel.model.vo.ChartVO;
import com.demo.daniel.repository.AttachmentRepository;
import com.demo.daniel.util.AppConstants;
import com.demo.daniel.util.ChartUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ChartAttachmentService {

    @Autowired
    private AttachmentRepository attachmentRepository;

    /**
     * 各存储平台的文件数量与体积,数量走柱、体积走线,分列左右两个 Y 轴
     */
    @Transactional(readOnly = true)
    public ChartVO getPlatformStats() {
        Map<String, List<Attachment>> byPlatform = attachmentRepository.findAll().stream()
                .collect(Collectors.groupingBy(attachment ->
                        StringUtils.isBlank(attachment.getPlatform()) ? "未知" : attachment.getPlatform()));

        List<String> platforms = byPlatform.entrySet().stream()
                .sorted(Comparator.comparingLong((Map.Entry<String, List<Attachment>> entry) -> totalSize(entry.getValue())).reversed())
                .map(Map.Entry::getKey)
                .toList();

        int[] counts = new int[platforms.size()];
        int[] sizes = new int[platforms.size()];
        for (int i = 0; i < platforms.size(); i++) {
            List<Attachment> attachments = byPlatform.get(platforms.get(i));
            counts[i] = attachments.size();
            // 体积用 KB 保留精度,换算成 MB 后小文件会被抹成 0
            sizes[i] = (int) Math.round(totalSize(attachments) / 1024.0);
        }

        return ChartUtils.of("存储平台文件数量与体积", AppConstants.COMBO, platforms.toArray(new String[0]),
                ChartVO.SeriesData.builder().name("文件数").data(counts)
                        .type(AppConstants.BAR).yAxisIndex(0).build(),
                ChartVO.SeriesData.builder().name("体积(KB)").data(sizes)
                        .type(AppConstants.LINE).yAxisIndex(1).build());
    }

    private long totalSize(List<Attachment> attachments) {
        return attachments.stream().mapToLong(item -> item.getSize() == null ? 0L : item.getSize()).sum();
    }
}
