package com.practice.springbootserver.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 系统菜单：菜单类型分目录（DIR）/ 页面（PAGE）/ 操作按钮（BUTTON）。
 * 页面权限标识由访问路径自动生成（如 /system/user -> system:user），
 * 页面的增删改查操作以子节点按钮形式挂载（如 system:user:add）。
 */
@Getter
@Setter
@Entity
@Table(name = "sys_menu", uniqueConstraints = @UniqueConstraint(name = "uk_sys_menu_name", columnNames = "name"))
public class SysMenu {

    public static final String TYPE_DIR = "DIR";
    public static final String TYPE_PAGE = "PAGE";
    public static final String TYPE_BUTTON = "BUTTON";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 上级菜单 ID，顶级为 null */
    @Column(name = "parent_id")
    private Long parentId;

    @Column(nullable = false, length = 64)
    private String title;

    /** 路由名称（唯一），与前端 route.name 对应 */
    @Column(nullable = false, length = 64)
    private String name;

    /** 前端访问路径，如 /system/user */
    @Column(length = 255)
    private String path;

    /** 侧边栏图标标识，与前端 icons 映射对应 */
    @Column(length = 64)
    private String icon;

    /** 菜单类型：DIR 目录 / PAGE 页面 / BUTTON 操作按钮 */
    @Column(name = "menu_type", length = 16)
    private String menuType = TYPE_PAGE;

    /** 权限标识，如 system:user（页面）、system:user:add（按钮）；为空表示无需授权 */
    @Column(length = 128)
    private String permission;

    @Column(nullable = false)
    private Integer sort = 0;

    /** 1 启用，0 停用 */
    @Column(nullable = false)
    private Integer status = 1;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
        if (status == null) {
            status = 1;
        }
        if (sort == null) {
            sort = 0;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
