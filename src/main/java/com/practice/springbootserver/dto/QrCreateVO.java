package com.practice.springbootserver.dto;

/**
 * 扫码登录二维码：ticket 为本次登录会话标识（前端轮询用），content 为二维码内容（App 扫码解析出 ticket）
 */
public record QrCreateVO(String ticket, String content, long expiresIn) {
}
