package com.practice.springbootserver.dto;

/** 注册请求：账号、密码、昵称（可选） */
public record RegisterRequest(String username, String password, String nickname) {
}
