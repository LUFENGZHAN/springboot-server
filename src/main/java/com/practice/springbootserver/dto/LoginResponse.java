package com.practice.springbootserver.dto;

/**
 * 登录成功返回：tokenName 为请求头名称，tokenValue 为登录凭证，expiresIn 为有效期（秒，-1 表示永久），
 * refreshToken 用于登录过期后无感刷新（本端使用，请妥善保存）
 */
public record LoginResponse(String tokenName, String tokenValue, long expiresIn, String refreshToken, UserInfoVO user) {
}
