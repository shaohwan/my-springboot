package com.demo.daniel.model.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * 公告阅读记录,一个用户一条公告一行,deleted 表示用户自己在站内消息里把它删掉了
 */
@Entity
@Table(name = "sys_notice_read",
        uniqueConstraints = @UniqueConstraint(name = "uk_notice_user", columnNames = {"notice_id", "user_id"}))
@Data
@NoArgsConstructor
@AllArgsConstructor
public class NoticeRead {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    // 只存 ID 不建关联,避免删公告/删用户时被外键挡住
    @Column(name = "notice_id", nullable = false)
    private Long noticeId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    // 站内消息里被本人删除
    @Column(name = "is_deleted")
    private Boolean deleted = Boolean.FALSE;

    @CreationTimestamp
    @Column(name = "read_time")
    private LocalDateTime readTime;

    public NoticeRead(Long noticeId, Long userId, Boolean deleted) {
        this.noticeId = noticeId;
        this.userId = userId;
        this.deleted = deleted;
    }
}
