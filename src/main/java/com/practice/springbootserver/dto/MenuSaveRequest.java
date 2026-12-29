package com.practice.springbootserver.dto;

/** 新增/编辑菜单请求 */
public record MenuSaveRequest(
        Long parentId,
        String title,
        String name,
        String path,
        String icon,
        String permission,
        Integer sort,
        Integer status
) {
}
