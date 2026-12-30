package com.practice.springbootserver.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** 角色-菜单关联表：决定角色能看到哪些页面，以及页面上拥有哪些操作权限（add/edit/delete） */
@Getter
@Setter
@Entity
@Table(name = "sys_role_menu", uniqueConstraints = @UniqueConstraint(name = "uk_sys_role_menu", columnNames = {"role_id", "menu_id"}))
public class SysRoleMenu {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "role_id", nullable = false, length = 36)
    private String roleId;

    @Column(name = "menu_id", nullable = false, length = 36)
    private String menuId;

    /** 该页面授予的操作权限（逗号分隔）：add,edit,delete；为空表示仅有查看权限 */
    @Column(length = 255)
    private String actions;

    public SysRoleMenu() {
    }

    public SysRoleMenu(String roleId, String menuId) {
        this(roleId, menuId, null);
    }

    public SysRoleMenu(String roleId, String menuId, String actions) {
        this.roleId = roleId;
        this.menuId = menuId;
        this.actions = actions;
    }

    public List<String> actionList() {
        if (actions == null || actions.isBlank()) {
            return List.of();
        }
        return Arrays.stream(actions.split(","))
                .map(String::trim)
                .filter(action -> !action.isEmpty())
                .distinct()
                .toList();
    }

    @PrePersist
    protected void onCreate() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
    }
}
