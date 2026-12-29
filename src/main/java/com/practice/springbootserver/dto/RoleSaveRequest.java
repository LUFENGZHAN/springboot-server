package com.practice.springbootserver.dto;

import java.util.List;

/** 新增/编辑角色请求：menuIds 为角色授权的菜单 ID 列表 */
public record RoleSaveRequest(
        String code,
        String name,
        String description,
        Integer status,
        List<Long> menuIds
) {
}
