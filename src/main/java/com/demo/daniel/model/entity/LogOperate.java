package com.demo.daniel.model.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "sys_log_operate")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LogOperate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "module")
    private String module;

    // 操作名
    @Column(name = "name")
    private String name;

    @Column(name = "request_uri")
    private String requestUri;

    @Column(name = "request_method")
    private String requestMethod;

    // 富文本一类参数整段会进来,varchar(255) 存不下,建表直接给 text
    @Column(name = "request_parameters", columnDefinition = "text")
    private String requestParameters;

    @Column(name = "ip")
    private String ip;

    @Column(name = "address")
    private String address;

    @Column(name = "user_agent")
    private String userAgent;

    @Column(name = "type")
    private LogOperateType type;

    @Column(name = "status")
    private LogStatus status;

    @Column(name = "duration")
    private Long duration;

    @Column(name = "username")
    private String username;

    @Column(name = "result_message")
    private String resultMessage;

    @CreationTimestamp
    @Column(name = "create_time")
    private LocalDateTime createTime;
}
