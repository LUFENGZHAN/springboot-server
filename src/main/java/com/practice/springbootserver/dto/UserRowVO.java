package com.practice.springbootserver.dto;

import com.practice.springbootserver.entity.SysRole;
import com.practice.springbootserver.entity.SysUser;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public record UserRowVO(
        String id,
        String username,
        String nickname,
        String email,
        String roleId,
        String roleCode,
        String roleName,
        Integer status,
        String createdAt
) {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static UserRowVO from(SysUser user, SysRole role) {
        return new UserRowVO(
                user.getId(),
                user.getUsername(),
                user.getNickname(),
                user.getEmail(),
                user.getRoleId(),
                role == null ? null : role.getCode(),
                role == null ? null : role.getName(),
                user.getStatus(),
                format(user.getCreatedAt())
        );
    }

    private static String format(LocalDateTime time) {
        return time == null ? "" : FORMATTER.format(time);
    }
}
