package com.practice.springbootserver.dto;

import com.practice.springbootserver.entity.SysUser;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public record UserInfoVO(
        Long id,
        String username,
        String nickname,
        String avatar,
        String email,
        String createdAt
) {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static UserInfoVO from(SysUser user) {
        return new UserInfoVO(
                user.getId(),
                user.getUsername(),
                user.getNickname(),
                user.getAvatar(),
                user.getEmail(),
                format(user.getCreatedAt())
        );
    }

    private static String format(LocalDateTime time) {
        return time == null ? "" : FORMATTER.format(time);
    }
}
