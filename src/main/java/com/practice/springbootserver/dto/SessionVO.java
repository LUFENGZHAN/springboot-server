package com.practice.springbootserver.dto;

/**
 * 会话信息：tokenValue 用于踢下线，current 标识是否为当前请求所在会话，online 标识是否仍在线
 */
public record SessionVO(
        String tokenValue,
        String device,
        String ip,
        String userAgent,
        String loginAt,
        boolean current,
        boolean online
) {
}
