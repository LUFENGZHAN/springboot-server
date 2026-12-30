package com.practice.springbootserver.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * 系统菜单：菜单类型分目录（DIR）/ 页面（PAGE）；旧版本的 BUTTON 节点会在启动时迁移并清理。
 * 页面权限标识由访问路径自动生成（如 /system/user -> system:user），
 * 页面的查看/新增/编辑/删除权限统一存放在 permissions 字段（逗号分隔，如 system:user,system:user:add,...）。
 */
@Getter
@Setter
@Entity
@Table(name = "sys_menu", uniqueConstraints = @UniqueConstraint(name = "uk_sys_menu_name", columnNames = "name"))
public class SysMenu {

    public static final String TYPE_DIR = "DIR";
    public static final String TYPE_PAGE = "PAGE";
    public static final String TYPE_BUTTON = "BUTTON";

    /** 主键使用 UUID，便于不同环境导入导出时按 ID 精确匹配 */
    @Id
    @Column(length = 36)
    private String id;

    /** 上级菜单 ID，顶级为 null */
    @Column(name = "parent_id", length = 36)
    private String parentId;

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

    /** 权限标识，如 system:user（页面）；为空表示无需授权 */
    @Column(length = 128)
    private String permission;

    /** 页面权限标识列表（逗号分隔）：查（基础权限）+ 增/改/删，如 system:user,system:user:add,... */
    @Column(length = 1024)
    private String permissions;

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
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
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

    /** 页面权限标识列表 */
    public List<String> permissionCodes() {
        if (permissions == null || permissions.isBlank()) {
            return List.of();
        }
        return Arrays.stream(permissions.split(","))
                .map(String::trim)
                .filter(code -> !code.isEmpty())
                .distinct()
                .toList();
    }

    public void setPermissionCodes(List<String> codes) {
        this.permissions = codes == null || codes.isEmpty()
                ? null
                : String.join(",", codes.stream().distinct().toList());
    }
}
