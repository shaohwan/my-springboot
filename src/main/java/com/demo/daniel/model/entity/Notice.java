package com.demo.daniel.model.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "sys_notice")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Notice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "title", nullable = false)
    private String title;

    // 富文本的表格标签很占字符,TEXT 只有 64K,给到 MEDIUMTEXT
    @Column(name = "content", columnDefinition = "mediumtext")
    private String content;

    // 附件 ID 列表,逗号分隔,附件本身还是存在 sys_attachment
    @Column(name = "attachment_ids")
    private String attachmentIds;

    // 公告状态,草稿不会出现在小铃铛里
    @Column(name = "status")
    private NoticeStatus status = NoticeStatus.DRAFT;

    // 置顶的公告在铃铛和列表里排最前
    @Column(name = "is_top")
    private Boolean top = Boolean.FALSE;

    // 发布人,首次发布时记录
    @Column(name = "publisher")
    private String publisher;

    @Column(name = "publish_time")
    private LocalDateTime publishTime;

    @CreationTimestamp
    @Column(name = "create_time")
    private LocalDateTime createTime;

    @UpdateTimestamp
    @Column(name = "update_time")
    private LocalDateTime updateTime;
}
