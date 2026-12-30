package com.practice.springbootserver.dto;

import com.practice.springbootserver.entity.SysMenu;

/** 菜单树节点：页面权限统一放在 permissions 数组（查 + 增/改/删） */
public record MenuVO(
        String id,
        String parentId,
        String menuType,
        String title,
        String name,
        String path,
        String icon,
        String permission,
        java.util.List<String> permissions,
        Integer sort,
        Integer status,
        java.util.List<MenuVO> children
) {

    public static MenuVO from(SysMenu menu, java.util.List<MenuVO> children) {
        return new MenuVO(
                menu.getId(),
                menu.getParentId(),
                menu.getMenuType(),
                menu.getTitle(),
                menu.getName(),
                menu.getPath(),
                menu.getIcon(),
                menu.getPermission(),
                menu.permissionCodes(),
                menu.getSort(),
                menu.getStatus(),
                children
        );
    }
}
