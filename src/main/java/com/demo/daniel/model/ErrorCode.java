package com.demo.daniel.model;

import lombok.Getter;

@Getter
public enum ErrorCode {
    SUCCESS(200, "操作成功"),
    BAD_REQUEST(400, "请求参数错误"),
    UNAUTHORIZED(401, "未授权"),
    FORBIDDEN(403, "访问被禁止"),
    NOT_FOUND(404, "资源未找到"),
    INTERNAL_SERVER_ERROR(500, "系统内部错误"),

    // 业务错误码
    USER_NOT_EXIST(1001, "用户不存在"),
    INVALID_CREDENTIALS(1002, "用户名或密码错误"),
    USERNAME_EXISTS(1003, "用户名已存在"),
    USER_IS_LOGIN(1004, "用户已经登录"),
    USER_DISABLED(1005, "用户被禁用"),
    OLD_PASSWORD_INCORRECT(1006, "原密码错误"),

    ROLE_NOT_EXIST(1007, "角色不存在"),
    ROLE_IN_USE(1008, "角色正被使用"),

    PERMISSION_NOT_EXIST(1009, "权限不存在"),
    PERMISSION_IN_USE(1010, "权限正被使用"),

    LOG_OPERATE_NOT_EXIST(1011, "操作日志不存在"),

    FILE_NOT_EXIST(1012, "文件不存在"),

    JOB_LOG_NOT_EXIST(1013, "任务日志不存在"),

    POSITION_NOT_EXIST(1014, "岗位不存在"),
    POSITION_IN_USE(1015, "岗位正被使用"),

    ORG_NOT_EXIST(1016, "机构不存在"),
    ORG_IN_USE(1017, "机构正被使用"),

    NOTICE_NOT_EXIST(1018, "公告不存在"),

    USER_NOT_ONLINE(1019, "该会话已不在线"),

    MAIL_SEND_FAILED(1020, "邮件发送失败"),
    MAIL_LOG_NOT_EXIST(1021, "邮件记录不存在");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
