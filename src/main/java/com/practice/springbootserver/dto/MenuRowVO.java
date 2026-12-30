package com.practice.springbootserver.dto;

import com.practice.springbootserver.entity.SysMenu;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** 菜单管理分页列表行（扁平结构，不含子节点） */
public record MenuRowVO(
        String id,
        String parentId,
        String parentTitle,
        String menuType,
        String title,
        String name,
        String path,
        String icon,
        String permission,
        List<String> permissions,
        Integer sort,
        Integer status,
        String createdAt,
        String updatedAt
) {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static MenuRowVO from(SysMenu menu, String parentTitle) {
        return new MenuRowVO(
                menu.getId(),
                menu.getParentId(),
                parentTitle,
                menu.getMenuType(),
                menu.getTitle(),
                menu.getName(),
                menu.getPath(),
                menu.getIcon(),
                menu.getPermission(),
                menu.permissionCodes(),
                menu.getSort(),
                menu.getStatus(),
                format(menu.getCreatedAt()),
                format(menu.getUpdatedAt())
        );
    }

    private static String format(LocalDateTime time) {
        return time == null ? "" : FORMATTER.format(time);
    }
}
