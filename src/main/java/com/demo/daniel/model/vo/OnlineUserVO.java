package com.demo.daniel.model.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 在线会话,一行就是一次登录,数据全取自会话记录本身
 */
@Data
public class OnlineUserVO {

    /**
     * 强制下线靠它定位到具体哪一端
     */
    private String sessionId;

    private Long userId;

    private String username;

    private String realName;

    private Boolean superAdmin;

    private String ip;

    /**
     * IP 归属地,登录时由 ip2region 解析后存在会话记录里
     */
    private String address;

    private String browser;

    private String os;

    private String userAgent;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime loginTime;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime tokenExpiry;

    /**
     * refresh token 剩余有效分钟数
     */
    private Long remainMinutes;
}
