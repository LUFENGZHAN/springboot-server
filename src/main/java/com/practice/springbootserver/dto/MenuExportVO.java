package com.practice.springbootserver.dto;

import java.util.List;

/** 菜单导出文件结构：可供另一环境直接导入 */
public record MenuExportVO(
        String version,
        String exportedAt,
        List<MenuVO> menus
) {
}
