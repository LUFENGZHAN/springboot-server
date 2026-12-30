-- =============================================================
-- practice-web 一键初始化数据库脚本（MySQL 8）
--
-- 用法（默认创建并使用 practice_web 库）：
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
--   3. 包含：4 张业务表、内置角色（admin / user）、基础菜单（页面权限存放在 permissions 字段）、
--      默认管理员 admin / 320332369；
--   4. 所有表主键均使用 UUID（varchar(36)），便于跨环境导入导出与数据同步时按 ID 精确匹配；
--   5. 应用启动时 DataInitializer 仍会增量补齐缺失数据，不会覆盖已有数据；
--      旧库（主键为自增 bigint、菜单含按钮子节点）升级启动时会由 PrimaryKeyUuidMigration /
--      MenuPermissionMigration 自动迁移。
-- =============================================================

CREATE DATABASE IF NOT EXISTS `practice_web`
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE `practice_web`;

-- -------------------------------------------------------------
-- 表结构（与实体定义保持一致）
-- -------------------------------------------------------------

CREATE TABLE IF NOT EXISTS `sys_user`
(
    `id`         varchar(36)  NOT NULL COMMENT '主键（UUID）',
    `username`   varchar(64)  NOT NULL COMMENT '登录账号',
    `password`   varchar(100) NOT NULL COMMENT 'BCrypt 加密后的密码',
    `nickname`   varchar(64)  DEFAULT NULL COMMENT '昵称',
    `avatar`     varchar(255) DEFAULT NULL COMMENT '头像地址',
    `email`      varchar(128) DEFAULT NULL COMMENT '邮箱',
    `role_id`    varchar(36)  DEFAULT NULL COMMENT '角色 ID（UUID，sys_role.id）',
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
    `id`          varchar(36)  NOT NULL COMMENT '主键（UUID）',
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
    `id`         varchar(36)  NOT NULL COMMENT '主键（UUID）',
    `parent_id`  varchar(36)  DEFAULT NULL COMMENT '上级菜单 ID（UUID），顶级为空',
    `menu_type`  varchar(16)  NOT NULL DEFAULT 'PAGE' COMMENT '菜单类型：DIR 目录 / PAGE 页面 / BUTTON 操作按钮',
    `title`      varchar(64)  NOT NULL COMMENT '菜单名称',
    `name`       varchar(64)  NOT NULL COMMENT '路由名称（唯一）',
    `path`       varchar(255) DEFAULT NULL COMMENT '前端访问路径',
    `icon`       varchar(64)  DEFAULT NULL COMMENT '图标标识',
    `permission` varchar(128) DEFAULT NULL COMMENT '页面基础权限标识（查看），由路径自动生成（如 system:user）',
    `permissions` varchar(1024) DEFAULT NULL COMMENT '页面权限列表（逗号分隔）：查 + 增/改/删，如 system:user,system:user:add,...',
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
    `id`      varchar(36)      NOT NULL COMMENT '主键（UUID）',
    `role_id` varchar(36)      NOT NULL COMMENT '角色 ID（UUID）',
    `menu_id` varchar(36)      NOT NULL COMMENT '页面菜单 ID（UUID）',
    `actions` varchar(255)     DEFAULT NULL COMMENT '该页面授予的操作权限（逗号分隔）：add/edit/delete；空表示仅查看',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_role_menu` (`role_id`, `menu_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '角色-页面权限关联表';

-- -------------------------------------------------------------
-- 初始化数据
-- -------------------------------------------------------------

-- 1. 内置角色
INSERT IGNORE INTO `sys_role` (`id`, `code`, `name`, `description`, `status`, `created_at`, `updated_at`)
VALUES ('20000000-0000-4000-8000-000000000001', 'admin', '超级管理员', '内置管理员角色，拥有全部权限', 1, NOW(), NOW()),
       ('20000000-0000-4000-8000-000000000002', 'user', '普通用户', '内置普通用户角色，可访问工作台与个人中心', 1, NOW(), NOW());

-- 2. 顶级菜单：工作台（页面）、系统管理（目录）、个人中心（页面）、文件上传（页面）
INSERT IGNORE INTO `sys_menu` (`id`, `parent_id`, `menu_type`, `title`, `name`, `path`, `icon`, `permission`, `permissions`, `sort`, `status`, `created_at`, `updated_at`)
VALUES ('10000000-0000-4000-8000-000000000001', NULL, 'PAGE', '工作台', 'home', '/home', 'home', NULL, NULL, 1, 1, NOW(), NOW()),
       ('10000000-0000-4000-8000-000000000002', NULL, 'DIR', '系统管理', 'system', '/system', 'setting', NULL, NULL, 2, 1, NOW(), NOW()),
       ('10000000-0000-4000-8000-000000000003', NULL, 'PAGE', '个人中心', 'profile', '/profile', 'user', NULL, NULL, 3, 1, NOW(), NOW()),
       ('10000000-0000-4000-8000-000000000004', NULL, 'PAGE', '文件上传', 'files', '/files', 'upload', 'files', 'files', 3, 1, NOW(), NOW());

-- 3. 系统管理下的页面菜单（页面权限统一放在 permissions：查 + 增/改/删）
INSERT IGNORE INTO `sys_menu` (`id`, `parent_id`, `menu_type`, `title`, `name`, `path`, `icon`, `permission`, `permissions`, `sort`, `status`, `created_at`, `updated_at`)
VALUES ('10000000-0000-4000-8000-000000000005', '10000000-0000-4000-8000-000000000002', 'PAGE', '菜单管理', 'menu', '/system/menu', 'menu', 'system:menu', 'system:menu,system:menu:add,system:menu:edit,system:menu:delete', 1, 1, NOW(), NOW()),
       ('10000000-0000-4000-8000-000000000006', '10000000-0000-4000-8000-000000000002', 'PAGE', '角色管理', 'role', '/system/role', 'role', 'system:role', 'system:role,system:role:add,system:role:edit,system:role:delete', 2, 1, NOW(), NOW()),
       ('10000000-0000-4000-8000-000000000007', '10000000-0000-4000-8000-000000000002', 'PAGE', '用户管理', 'user', '/system/user', 'user', 'system:user', 'system:user,system:user:add,system:user:edit,system:user:delete', 3, 1, NOW(), NOW());

-- 4. 房间管理（目录 + 页面）
INSERT IGNORE INTO `sys_menu` (`id`, `parent_id`, `menu_type`, `title`, `name`, `path`, `icon`, `permission`, `permissions`, `sort`, `status`, `created_at`, `updated_at`)
VALUES ('10000000-0000-4000-8000-000000000008', NULL, 'DIR', '房间管理', 'room', '/room', 'room', NULL, NULL, 4, 1, NOW(), NOW()),
       ('10000000-0000-4000-8000-000000000009', '10000000-0000-4000-8000-000000000008', 'PAGE', '房间工作台', 'roomWorkbench', '/room/workbench', 'online', 'room:workbench', 'room:workbench', 1, 1, NOW(), NOW()),
       ('10000000-0000-4000-8000-000000000010', '10000000-0000-4000-8000-000000000008', 'PAGE', '房间列表', 'roomList', '/room/list', 'room', 'room:list', 'room:list,room:list:add,room:list:edit,room:list:delete', 2, 1, NOW(), NOW());

-- 5. 配置中心（目录 + 页面：配置总览 / 模型管理 / 场景编排）
INSERT IGNORE INTO `sys_menu` (`id`, `parent_id`, `menu_type`, `title`, `name`, `path`, `icon`, `permission`, `permissions`, `sort`, `status`, `created_at`, `updated_at`)
VALUES ('10000000-0000-4000-8000-000000000011', NULL, 'DIR', '配置中心', 'config', '/config', 'config', NULL, NULL, 5, 1, NOW(), NOW()),
       ('10000000-0000-4000-8000-000000000012', '10000000-0000-4000-8000-000000000011', 'PAGE', '配置总览', 'configOverview', '/config/overview', 'config', 'config:overview', 'config:overview', 1, 1, NOW(), NOW()),
       ('10000000-0000-4000-8000-000000000013', '10000000-0000-4000-8000-000000000011', 'PAGE', '模型管理', 'modelList', '/config/models', 'cube', 'config:models', 'config:models,config:models:add,config:models:edit,config:models:delete', 2, 1, NOW(), NOW()),
       ('10000000-0000-4000-8000-000000000014', '10000000-0000-4000-8000-000000000011', 'PAGE', '场景编排', 'sceneEditor', '/config/scene', 'cube', 'config:scene', 'config:scene,config:scene:edit', 3, 1, NOW(), NOW());

-- 6. 角色授权：admin 拥有全部菜单（通配权限 *）；user 默认绑定工作台、个人中心
INSERT IGNORE INTO `sys_role_menu` (`id`, `role_id`, `menu_id`, `actions`)
SELECT UUID(), r.id, m.id, NULL
FROM `sys_role` r
         CROSS JOIN `sys_menu` m
WHERE r.`code` = 'admin';

INSERT IGNORE INTO `sys_role_menu` (`id`, `role_id`, `menu_id`, `actions`)
SELECT UUID(), r.id, m.id, NULL
FROM `sys_role` r
         JOIN `sys_menu` m ON m.`name` IN ('home', 'profile')
WHERE r.`code` = 'user';

-- 7. 默认管理员账号：admin / 320332369（BCrypt 哈希，登录后请立即修改密码）
INSERT IGNORE INTO `sys_user` (`id`, `username`, `password`, `nickname`, `status`, `role_id`, `created_at`, `updated_at`)
SELECT '40000000-0000-4000-8000-000000000001', 'admin', '$2a$10$FYctyLrxCMFODc7rlnUPBenIpgmmq8S5AlxZCbOf41Ek0vN3fNDeC', '超级管理员', 1, r.id, NOW(), NOW()
FROM `sys_role` r
WHERE r.`code` = 'admin';
