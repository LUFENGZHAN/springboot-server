package com.practice.springbootserver.dto;

import java.util.List;

/** 角色在某个页面上被授予的权限：menuId 页面菜单，actions 为操作权限（add/edit/delete），查看权限由该记录本身表示 */
public record RoleMenuGrantVO(
        String menuId,
        List<String> actions
) {
}
