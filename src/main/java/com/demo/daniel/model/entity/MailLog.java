package com.demo.daniel.model.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "sys_mail_log")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MailLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    // to 是 SQL 保留字,列名避开
    @Column(name = "to_addresses", length = 1000)
    private String toAddresses;

    @Column(name = "cc_addresses", length = 1000)
    private String ccAddresses;

    @Column(name = "subject")
    private String subject;

    // 正文整段留档,varchar(255) 存不下
    @Column(name = "content", columnDefinition = "text")
    private String content;

    @Column(name = "html")
    private Boolean html;

    @Column(name = "status")
    private LogStatus status;

    @Column(name = "error_message")
    private String errorMessage;

    @Column(name = "duration")
    private Long duration;

    @Column(name = "username")
    private String username;

    @CreationTimestamp
    @Column(name = "create_time")
    private LocalDateTime createTime;
}
