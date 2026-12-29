package com.practice.springbootserver.dto;

/** App 扫码后确认登录：ticket 来自二维码内容 */
public record QrConfirmRequest(String ticket) {
}
