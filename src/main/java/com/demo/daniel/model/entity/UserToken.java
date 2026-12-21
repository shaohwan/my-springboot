package com.demo.daniel.model.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "sys_user_token")
@Getter
@Setter
public class UserToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 会话号,登录时生成并写进 JWT 的 sid。一次登录一行,同账号多端各自独立
     */
    @Column(name = "session_id", unique = true, length = 36)
    private String sessionId;

    /**
     * 同账号允许多端在线,这里不再唯一
     */
    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "refresh_token", columnDefinition = "TEXT", nullable = false)
    private String refreshToken;

    @Column(name = "refresh_token_expiry", nullable = false)
    private LocalDateTime refreshTokenExpiry;

    /**
     * 下面几列是给在线用户列表用的,登录时落一次,免得再去登录日志里猜是哪一端
     */
    @Column(name = "login_time")
    private LocalDateTime loginTime;

    @Column(name = "ip", length = 64)
    private String ip;

    @Column(name = "address", length = 128)
    private String address;

    @Column(name = "user_agent", length = 512)
    private String userAgent;
}
