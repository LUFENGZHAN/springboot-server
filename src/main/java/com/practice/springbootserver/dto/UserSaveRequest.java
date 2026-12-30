package com.practice.springbootserver.dto;

/** 新增/编辑用户请求：新增时 username、password 必填；编辑时忽略 username、password */
public record UserSaveRequest(
        String username,
        String password,
        String nickname,
        String email,
        String roleId,
        Integer status
) {
}
