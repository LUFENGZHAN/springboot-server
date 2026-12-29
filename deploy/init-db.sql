-- =============================================================
-- practice-web 一键初始化数据库脚本（MySQL 8）
--
-- 推荐用法（会自动读取后端连接配置并替换库名，见 HELP.md「部署」章节）：
--   Windows：双击 deploy\init-db.bat，或执行 .\deploy\init-db.ps1
--   Linux / macOS：bash deploy/init-db.sh
--
-- 直接使用本 SQL（默认创建并使用 practice_web 库）：
--   Linux / macOS：
--     mysql --default-character-set=utf8mb4 -h 127.0.0.1 -u root -p < deploy/init-db.sql
--   Windows cmd（PowerShell 不支持 < 重定向）：
--     mysql --default-character-set=utf8mb4 -h 127.0.0.1 -u root -p < deploy\init-db.sql
--   MySQL 客户端内：
--     source E:/a_java_demo/springboot-server/deploy/init-db.sql;
--
-- 说明：
--   1. 脚本幂等，可重复执行（CREATE DATABASE/TABLE IF NOT EXISTS、INSERT IGNORE）；
--   2. 默认库名 practice_web；如需改名，请同时修改下面的 CREATE DATABASE / USE
--      以及后端配置中的 DB_NAME（或直接使用上面的 init-db 脚本自动替换）；
--   3. 包含：4 张业务表、内置角色（admin / user）、基础菜单与页面操作按钮、
--      默认管理员 admin / 320332369；
--   4. 应用启动时 DataInitializer 仍会增量补齐缺失数据，不会覆盖已有数据。
-- =============================================================

CREATE DATABASE IF NOT EXISTS `practice_web`
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE `practice_web`;

-- -------------------------------------------------------------
-- 表结构（与 src/main/resources/db/schema.sql 保持一致）
-- -------------------------------------------------------------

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

-- -------------------------------------------------------------
-- 初始化数据
-- -------------------------------------------------------------

-- 1. 内置角色
INSERT IGNORE INTO `sys_role` (`code`, `name`, `description`, `status`, `created_at`, `updated_at`)
VALUES ('admin', '超级管理员', '内置管理员角色，拥有全部权限', 1, NOW(), NOW()),
       ('user', '普通用户', '内置普通用户角色，可访问工作台与个人中心', 1, NOW(), NOW());

-- 2. 顶级菜单：工作台（页面）、系统管理（目录）、个人中心（页面）
INSERT IGNORE INTO `sys_menu` (`parent_id`, `menu_type`, `title`, `name`, `path`, `icon`, `permission`, `sort`, `status`, `created_at`, `updated_at`)
VALUES (NULL, 'PAGE', '工作台', 'home', '/home', 'home', NULL, 1, 1, NOW(), NOW()),
       (NULL, 'DIR', '系统管理', 'system', '/system', 'setting', NULL, 2, 1, NOW(), NOW()),
       (NULL, 'PAGE', '个人中心', 'profile', '/profile', 'user', NULL, 3, 1, NOW(), NOW());

-- 3. 系统管理下的页面菜单
INSERT IGNORE INTO `sys_menu` (`parent_id`, `menu_type`, `title`, `name`, `path`, `icon`, `permission`, `sort`, `status`, `created_at`, `updated_at`)
SELECT p.id, 'PAGE', '菜单管理', 'menu', '/system/menu', 'menu', 'system:menu', 1, 1, NOW(), NOW()
FROM `sys_menu` p
WHERE p.`name` = 'system';

INSERT IGNORE INTO `sys_menu` (`parent_id`, `menu_type`, `title`, `name`, `path`, `icon`, `permission`, `sort`, `status`, `created_at`, `updated_at`)
SELECT p.id, 'PAGE', '角色管理', 'role', '/system/role', 'role', 'system:role', 2, 1, NOW(), NOW()
FROM `sys_menu` p
WHERE p.`name` = 'system';

INSERT IGNORE INTO `sys_menu` (`parent_id`, `menu_type`, `title`, `name`, `path`, `icon`, `permission`, `sort`, `status`, `created_at`, `updated_at`)
SELECT p.id, 'PAGE', '用户管理', 'user', '/system/user', 'user', 'system:user', 3, 1, NOW(), NOW()
FROM `sys_menu` p
WHERE p.`name` = 'system';

-- 4. 内置页面的操作按钮（新增 / 编辑 / 删除），权限形如 system:user:add
INSERT IGNORE INTO `sys_menu` (`parent_id`, `menu_type`, `title`, `name`, `path`, `icon`, `permission`, `sort`, `status`, `created_at`, `updated_at`)
SELECT p.id,
       'BUTTON',
       a.title,
       CONCAT(p.name, '_', a.action),
       NULL,
       NULL,
       CONCAT(p.permission, ':', a.action),
       a.sort,
       1,
       NOW(),
       NOW()
FROM `sys_menu` p
         JOIN (SELECT 'add' AS action, '新增' AS title, 1 AS sort
               UNION ALL
               SELECT 'edit', '编辑', 2
               UNION ALL
               SELECT 'delete', '删除', 3) a
WHERE p.`name` IN ('menu', 'role', 'user')
  AND p.menu_type = 'PAGE';

-- 5. 角色授权：admin 拥有全部菜单与按钮；user 默认绑定工作台、个人中心
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.id, m.id
FROM `sys_role` r
         CROSS JOIN `sys_menu` m
WHERE r.`code` = 'admin';

INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.id, m.id
FROM `sys_role` r
         JOIN `sys_menu` m ON m.`name` IN ('home', 'profile')
WHERE r.`code` = 'user';

-- 6. 默认管理员账号：admin / 320332369（BCrypt 哈希，登录后请立即修改密码）
INSERT IGNORE INTO `sys_user` (`username`, `password`, `nickname`, `status`, `role_id`, `created_at`, `updated_at`)
SELECT 'admin', '$2a$10$FYctyLrxCMFODc7rlnUPBenIpgmmq8S5AlxZCbOf41Ek0vN3fNDeC', '超级管理员', 1, r.id, NOW(), NOW()
FROM `sys_role` r
WHERE r.`code` = 'admin';
