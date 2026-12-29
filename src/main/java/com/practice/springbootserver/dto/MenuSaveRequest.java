package com.practice.springbootserver.dto;

import java.util.List;

/**
 * 新增/编辑菜单请求（简化版）：
 * - page=true 表示页面：权限标识由访问路径自动生成，actions 为勾选的操作权限（add/edit/delete）；
 * - page=false 表示目录：仅用于分组，不需要权限标识。
 */
public record MenuSaveRequest(
        Long parentId,
        String title,
        String name,
        String path,
        String icon,
        Integer sort,
        Integer status,
        Boolean page,
        List<String> actions
) {
}
