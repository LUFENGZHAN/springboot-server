package com.practice.springbootserver.common;

/**
 * 统一响应结构，与前端 request/index.ts 的约定保持一致：
 * 成功时 code 为 200，业务数据放在 data 中，错误信息放在 msg 中。
 */
public record R<T>(int code, String msg, T data) {

    public static <T> R<T> ok(T data) {
        return new R<>(200, "success", data);
    }

    public static R<Void> ok() {
        return new R<>(200, "success", null);
    }

    public static <T> R<T> error(int code, String msg) {
        return new R<>(code, msg, null);
    }
}
