package com.practice.springbootserver.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 旧版本所有业务表主键使用自增 bigint，升级为 UUID（varchar(36)）后需要迁移：
 * 启动时检测字段类型或非 UUID 主键，自动把 sys_menu / sys_role / sys_user / sys_role_menu
 * 的主键及外键引用统一转换为 UUID，已迁移过的库不会重复执行。
 */
@Component
@Order(0)
public class PrimaryKeyUuidMigration implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PrimaryKeyUuidMigration.class);

    private static final String UUID_REGEX =
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$";

    private final JdbcTemplate jdbcTemplate;

    public PrimaryKeyUuidMigration(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (columnType("sys_user", "id") == null || columnType("sys_role", "id") == null
                || columnType("sys_menu", "id") == null || columnType("sys_role_menu", "id") == null) {
            return;
        }
        boolean needsTypeChange = isNumericType(columnType("sys_menu", "id"))
                || isNumericType(columnType("sys_menu", "parent_id"))
                || isNumericType(columnType("sys_role", "id"))
                || isNumericType(columnType("sys_user", "id"))
                || isNumericType(columnType("sys_user", "role_id"))
                || isNumericType(columnType("sys_role_menu", "id"))
                || isNumericType(columnType("sys_role_menu", "role_id"))
                || isNumericType(columnType("sys_role_menu", "menu_id"));
        boolean hasNonUuidId = hasNonUuidId("sys_menu") || hasNonUuidId("sys_role")
                || hasNonUuidId("sys_user") || hasNonUuidId("sys_role_menu");
        if (!needsTypeChange && !hasNonUuidId) {
            return;
        }
        log.info("检测到旧版数值主键，开始迁移为 UUID（sys_user / sys_role / sys_menu / sys_role_menu）");

        jdbcTemplate.execute("ALTER TABLE sys_menu MODIFY COLUMN id varchar(36) NOT NULL, MODIFY COLUMN parent_id varchar(36) NULL");
        jdbcTemplate.execute("ALTER TABLE sys_role MODIFY COLUMN id varchar(36) NOT NULL");
        jdbcTemplate.execute("ALTER TABLE sys_user MODIFY COLUMN id varchar(36) NOT NULL, MODIFY COLUMN role_id varchar(36) NULL");
        jdbcTemplate.execute("ALTER TABLE sys_role_menu MODIFY COLUMN id varchar(36) NOT NULL, "
                + "MODIFY COLUMN role_id varchar(36) NOT NULL, MODIFY COLUMN menu_id varchar(36) NOT NULL");

        jdbcTemplate.execute("DROP TABLE IF EXISTS tmp_pk_uuid_map");
        jdbcTemplate.execute("CREATE TABLE tmp_pk_uuid_map ("
                + "tbl varchar(16) NOT NULL, "
                + "old_id varchar(36) NOT NULL, "
                + "new_id varchar(36) NOT NULL, "
                + "PRIMARY KEY (tbl, old_id)"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        mapTable("menu", "sys_menu");
        mapTable("role", "sys_role");
        mapTable("user", "sys_user");
        mapTable("role_menu", "sys_role_menu");

        // 先更新外键引用，再更新主键本身
        jdbcTemplate.update("UPDATE sys_role_menu rm JOIN tmp_pk_uuid_map m "
                + "ON m.tbl = 'menu' AND rm.menu_id = m.old_id SET rm.menu_id = m.new_id");
        jdbcTemplate.update("UPDATE sys_role_menu rm JOIN tmp_pk_uuid_map m "
                + "ON m.tbl = 'role' AND rm.role_id = m.old_id SET rm.role_id = m.new_id");
        jdbcTemplate.update("UPDATE sys_menu c JOIN tmp_pk_uuid_map m "
                + "ON m.tbl = 'menu' AND c.parent_id = m.old_id SET c.parent_id = m.new_id");
        jdbcTemplate.update("UPDATE sys_user u JOIN tmp_pk_uuid_map m "
                + "ON m.tbl = 'role' AND u.role_id = m.old_id SET u.role_id = m.new_id");

        jdbcTemplate.update("UPDATE sys_role_menu rm JOIN tmp_pk_uuid_map m "
                + "ON m.tbl = 'role_menu' AND rm.id = m.old_id SET rm.id = m.new_id");
        jdbcTemplate.update("UPDATE sys_menu c JOIN tmp_pk_uuid_map m "
                + "ON m.tbl = 'menu' AND c.id = m.old_id SET c.id = m.new_id");
        jdbcTemplate.update("UPDATE sys_role r JOIN tmp_pk_uuid_map m "
                + "ON m.tbl = 'role' AND r.id = m.old_id SET r.id = m.new_id");
        jdbcTemplate.update("UPDATE sys_user u JOIN tmp_pk_uuid_map m "
                + "ON m.tbl = 'user' AND u.id = m.old_id SET u.id = m.new_id");
        jdbcTemplate.execute("DROP TABLE tmp_pk_uuid_map");

        log.info("主键 UUID 迁移完成，旧登录会话与刷新凭证需重新登录后生效");
    }

    private void mapTable(String key, String table) {
        jdbcTemplate.update("INSERT INTO tmp_pk_uuid_map (tbl, old_id, new_id) "
                + "SELECT ?, id, UUID() FROM " + table + " WHERE id NOT REGEXP ?", key, UUID_REGEX);
    }

    private boolean hasNonUuidId(String table) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE id NOT REGEXP ?", Long.class, UUID_REGEX);
        return count != null && count > 0;
    }

    private String columnType(String table, String column) {
        return jdbcTemplate.query(
                "SELECT DATA_TYPE FROM information_schema.COLUMNS "
                        + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?",
                rs -> rs.next() ? rs.getString(1) : null,
                table, column);
    }

    private static boolean isNumericType(String type) {
        if (type == null) {
            return false;
        }
        String lower = type.toLowerCase();
        return lower.contains("int") || lower.contains("decimal") || lower.contains("numeric");
    }
}
