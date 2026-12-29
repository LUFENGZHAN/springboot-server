package com.practice.springbootserver.dto;

/**
 * 无感刷新登录态的请求体：refreshToken 由登录接口（/auth/login）或上一次刷新返回
 */
public record RefreshRequest(String refreshToken) {
}
