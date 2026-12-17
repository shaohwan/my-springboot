package com.demo.daniel.model.dto;

import com.demo.daniel.model.entity.NoticeStatus;
import lombok.Data;

import java.util.List;

@Data
public class NoticeUpsertDTO {

    private Long id;

    private String title;

    private String content;

    private NoticeStatus status;

    private Boolean top;

    // 接收部门 ID,和接收人一起留空表示全员可见
    private List<Long> orgIds;

    // 接收人 ID
    private List<Long> userIds;

    // 附件 ID
    private List<Long> attachmentIds;
}
