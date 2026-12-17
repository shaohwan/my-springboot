package com.demo.daniel.model.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 公告接收对象,部门和人混在一张表里,留空表示全员可见
 */
@Entity
@Table(name = "sys_notice_receiver")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class NoticeReceiver {

    // 接收对象类型: 0-部门 1-用户
    public static final int TYPE_ORG = 0;
    public static final int TYPE_USER = 1;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "notice_id", nullable = false)
    private Long noticeId;

    @Column(name = "receiver_type", nullable = false)
    private Integer type;

    // 部门或用户 ID,只存 ID 不建关联,避免删除部门或用户时受外键约束
    @Column(name = "receiver_id", nullable = false)
    private Long targetId;

    public static NoticeReceiver ofOrg(Long noticeId, Long orgId) {
        return new NoticeReceiver(null, noticeId, TYPE_ORG, orgId);
    }

    public static NoticeReceiver ofUser(Long noticeId, Long userId) {
        return new NoticeReceiver(null, noticeId, TYPE_USER, userId);
    }
}
