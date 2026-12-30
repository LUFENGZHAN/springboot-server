package com.practice.springbootserver.dto;

import com.practice.springbootserver.entity.SysRole;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

public record RoleVO(
        String id,
        String code,
        String name,
        String description,
        Integer status,
        List<RoleMenuGrantVO> menus,
        String createdAt
) {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static RoleVO from(SysRole role, List<RoleMenuGrantVO> menus) {
        return new RoleVO(
                role.getId(),
                role.getCode(),
                role.getName(),
                role.getDescription(),
                role.getStatus(),
                menus,
                format(role.getCreatedAt())
        );
    }

    private static String format(LocalDateTime time) {
        return time == null ? "" : FORMATTER.format(time);
    }
}
