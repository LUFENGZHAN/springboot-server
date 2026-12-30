package com.practice.springbootserver.dto;

import java.util.List;

/** 新增/编辑角色请求：menus 为角色授权的页面及其操作权限列表 */
public record RoleSaveRequest(
        String code,
        String name,
        String description,
        Integer status,
        List<RoleMenuGrantVO> menus
) {
}
