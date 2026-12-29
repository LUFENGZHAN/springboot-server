-- =============================================================
-- practice-web 后台管理 表结构（MySQL 8）
-- 说明：
--   1. 默认配置 spring.jpa.hibernate.ddl-auto=update，应用启动时会自动建表/补字段，
--      正常情况下无需手动执行此脚本；
--   2. 迁移到新服务器时，也可先手动执行本脚本建表，再把 ddl-auto 改为 validate；
--   3. 初始管理员账号、内置角色（admin/user）、基础菜单由应用启动时的 DataInitializer 自动创建
--      （默认管理员 admin / 320332369），下面附带的 INSERT 仅在需要纯手工初始化时使用。
-- =============================================================

CREATE TABLE IF NOT EXISTS `sys_user`
(
    `id`         bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `username`   varchar(64)  NOT NULL COMMENT '登录账号',
    `password`   varchar(100) NOT NULL COMMENT 'BCrypt 加密后的密码',
    `nickname`   varchar(64)  DEFAULT NULL COMMENT '昵称',
    `avatar`     varchar(255) DEFAULT NULL COMMENT '头像地址',
    `email`      varchar(128) DEFAULT NULL COMMENT '邮箱',
    `role_id`    bigint       DEFAULT NULL COMMENT '角色 ID（sys_role.id）',
    `status`     int          NOT NULL DEFAULT 1 COMMENT '状态：1 启用，0 禁用',
    `created_at` datetime(6)  NOT NULL COMMENT '创建时间',
    `updated_at` datetime(6)  NOT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_user_username` (`username`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '后台用户表';

CREATE TABLE IF NOT EXISTS `sys_role`
(
    `id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `code`        varchar(64)  NOT NULL COMMENT '角色编码（唯一）：admin 超级管理员 / user 普通用户',
    `name`        varchar(64)  NOT NULL COMMENT '角色名称',
    `description` varchar(255) DEFAULT NULL COMMENT '角色描述',
    `status`      int          NOT NULL DEFAULT 1 COMMENT '状态：1 启用，0 禁用',
    `created_at`  datetime(6)  NOT NULL COMMENT '创建时间',
    `updated_at`  datetime(6)  NOT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_role_code` (`code`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '后台角色表';

CREATE TABLE IF NOT EXISTS `sys_menu`
(
    `id`         bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `parent_id`  bigint       DEFAULT NULL COMMENT '上级菜单 ID，顶级为空',
    `menu_type`  varchar(16)  NOT NULL DEFAULT 'PAGE' COMMENT '菜单类型：DIR 目录 / PAGE 页面 / BUTTON 操作按钮',
    `title`      varchar(64)  NOT NULL COMMENT '菜单名称',
    `name`       varchar(64)  NOT NULL COMMENT '路由名称（唯一）',
    `path`       varchar(255) DEFAULT NULL COMMENT '前端访问路径',
    `icon`       varchar(64)  DEFAULT NULL COMMENT '图标标识',
    `permission` varchar(128) DEFAULT NULL COMMENT '权限标识：页面由路径自动生成（如 system:user），按钮如 system:user:add',
    `sort`       int          NOT NULL DEFAULT 0 COMMENT '排序（升序）',
    `status`     int          NOT NULL DEFAULT 1 COMMENT '状态：1 启用，0 停用',
    `created_at` datetime(6)  NOT NULL COMMENT '创建时间',
    `updated_at` datetime(6)  NOT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_menu_name` (`name`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '后台菜单/权限表';

CREATE TABLE IF NOT EXISTS `sys_role_menu`
(
    `id`      bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
    `role_id` bigint NOT NULL COMMENT '角色 ID',
    `menu_id` bigint NOT NULL COMMENT '菜单 ID',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_role_menu` (`role_id`, `menu_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '角色-菜单关联表';

-- 可选：手工初始化默认管理员账号（密码明文为 320332369 的 BCrypt 哈希）
-- role_id 留空即可，应用启动时 DataInitializer 会自动补上内置 admin 角色
INSERT IGNORE INTO `sys_user` (`username`, `password`, `nickname`, `status`, `created_at`, `updated_at`)
VALUES ('admin', '$2a$10$FYctyLrxCMFODc7rlnUPBenIpgmmq8S5AlxZCbOf41Ek0vN3fNDeC', '超级管理员', 1, NOW(), NOW());
