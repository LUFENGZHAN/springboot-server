package com.practice.springbootserver.dto;

import com.practice.springbootserver.entity.SysMenu;

/** 菜单树节点 */
public record MenuVO(
        Long id,
        Long parentId,
        String menuType,
        String title,
        String name,
        String path,
        String icon,
        String permission,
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
                menu.getSort(),
                menu.getStatus(),
                children
        );
    }
}
