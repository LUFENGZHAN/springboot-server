package com.practice.springbootserver.dto;

import com.practice.springbootserver.entity.SysRole;
import com.practice.springbootserver.entity.SysUser;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

public record UserInfoVO(
        String id,
        String username,
        String nickname,
        String avatar,
        String email,
        String roleCode,
        String roleName,
        /* 当前用户拥有的权限标识，例如 system:user；管理员为 ["*"] */
        List<String> permissions,
        String createdAt
) {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static UserInfoVO from(SysUser user) {
        return from(user, null, List.of());
    }

    public static UserInfoVO from(SysUser user, SysRole role, List<String> permissions) {
        return from(user, role, permissions, user.getAvatar());
    }

    /**
     * @param avatar 对外展示的头像地址（由接口按当前请求补全为完整 URL，null 表示未上传头像）
     */
    public static UserInfoVO from(SysUser user, SysRole role, List<String> permissions, String avatar) {
        return new UserInfoVO(
                user.getId(),
                user.getUsername(),
                user.getNickname(),
                avatar,
                user.getEmail(),
                role == null ? null : role.getCode(),
                role == null ? null : role.getName(),
                permissions == null ? List.of() : permissions,
                format(user.getCreatedAt())
        );
    }

    private static String format(LocalDateTime time) {
        return time == null ? "" : FORMATTER.format(time);
    }
}
