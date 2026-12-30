package com.practice.springbootserver.dto;

import java.util.List;

/**
 * 新增/编辑菜单请求：
 * - page=true 表示页面：权限标识由访问路径自动生成，permissions 为勾选的页面权限（查 + 增/改/删，完整权限标识）；
 * - page=false 表示目录：仅用于分组，不需要权限标识。
 */
public record MenuSaveRequest(
        String parentId,
        String title,
        String name,
        String path,
        String icon,
        Integer sort,
        Integer status,
        Boolean page,
        List<String> permissions
) {
}
