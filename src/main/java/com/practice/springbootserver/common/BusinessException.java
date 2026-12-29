package com.practice.springbootserver.common;

/**
 * 业务异常，code 同时作为响应体 code 与 HTTP 状态码使用（400/401/403 等）。
 */
public class BusinessException extends RuntimeException {

    private final int code;

    public BusinessException(String message) {
        this(400, message);
    }

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
