package com.practice.springbootserver.dto;

import java.util.List;

/** 导入菜单请求：menus 为导出的菜单树（可包含目录、页面及其操作按钮子节点） */
public record MenuImportRequest(
        List<MenuVO> menus
) {
}
