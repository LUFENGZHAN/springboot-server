-- =============================================================
-- practice-web 后台管理 表结构（MySQL 8）
-- 说明：
--   1. 默认配置 spring.jpa.hibernate.ddl-auto=update，应用启动时会自动建表/补字段，
--      正常情况下无需手动执行此脚本；
--   2. 迁移到新服务器时，也可先手动执行本脚本建表，再把 ddl-auto 改为 validate；
--   3. 初始管理员账号由应用启动时的 DataInitializer 自动创建（默认 admin / admin123），
--      下面附带的 INSERT 仅在需要纯手工初始化时使用。
-- =============================================================

CREATE TABLE IF NOT EXISTS `sys_user`
(
    `id`         bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `username`   varchar(64)  NOT NULL COMMENT '登录账号',
    `password`   varchar(100) NOT NULL COMMENT 'BCrypt 加密后的密码',
    `nickname`   varchar(64)  DEFAULT NULL COMMENT '昵称',
    `avatar`     varchar(255) DEFAULT NULL COMMENT '头像地址',
    `email`      varchar(128) DEFAULT NULL COMMENT '邮箱',
    `status`     int          NOT NULL DEFAULT 1 COMMENT '状态：1 启用，0 禁用',
    `created_at` datetime(6)  NOT NULL COMMENT '创建时间',
    `updated_at` datetime(6)  NOT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_user_username` (`username`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '后台用户表';

-- 可选：手工初始化默认管理员账号（密码明文为 admin123 的 BCrypt 哈希）
INSERT IGNORE INTO `sys_user` (`username`, `password`, `nickname`, `status`, `created_at`, `updated_at`)
VALUES ('admin', '$2a$10$mHaRo0fSQyTDuLXxxPGhGuaZNlJaI1iYF6ojbTN.bypZZVvtIQbbm', '超级管理员', 1, NOW(), NOW());
