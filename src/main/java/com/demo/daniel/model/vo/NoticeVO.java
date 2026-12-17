package com.demo.daniel.model.vo;

import com.demo.daniel.model.entity.NoticeStatus;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class NoticeVO {

    private Long id;

    private String title;

    private String content;

    private NoticeStatus status;

    private Boolean top;

    private String publisher;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime publishTime;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;

    // 接收部门,和接收人一起留空表示全员可见
    private List<Long> orgIds;

    private List<String> orgNames;

    // 接收人
    private List<Long> userIds;

    private List<String> userNames;

    private List<AttachmentVO> attachments;

    // 当前用户是否已读,只有"我的公告"接口会填
    private Boolean read;
}
