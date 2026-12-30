package com.practice.springbootserver.dto;

/**
 * 会话信息：tokenValue 用于踢下线，current 标识是否为当前请求所在会话，
 * online 标识是否有真实 WebSocket 长连接（真实在线），active 标识 token 是否仍然有效（可被下线）
 */
public record SessionVO(
        String tokenValue,
        String device,
        String ip,
        String userAgent,
        String loginAt,
        boolean current,
        boolean online,
        boolean active
) {
}
