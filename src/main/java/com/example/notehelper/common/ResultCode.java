package com.example.notehelper.common;

import lombok.Getter;

@Getter
public enum ResultCode {

    SUCCESS(200, "操作成功"),
    PARAM_ERROR(400, "参数错误"),
    UNAUTHORIZED(401, "未登录或Token已过期"),
    FORBIDDEN(403, "无权限访问"),
    NOT_FOUND(404, "资源不存在"),
    SERVER_ERROR(500, "服务器内部错误"),

    USER_NOT_FOUND(1001, "用户不存在"),
    PASSWORD_ERROR(1002, "密码错误"),
    USER_EXISTS(1003, "用户名已存在"),
    NOTE_NOT_FOUND(1004, "笔记不存在"),
    TOKEN_INVALID(1005, "Token无效"),
    SHARE_EXPIRED(1006, "分享链接已过期"),
    AUDIT_FAILED(1007, "审核操作失败");

    private final Integer code;
    private final String msg;

    ResultCode(Integer code, String msg) {
        this.code = code;
        this.msg = msg;
    }
}