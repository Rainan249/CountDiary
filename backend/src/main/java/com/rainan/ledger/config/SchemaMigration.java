package com.rainan.ledger.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * 存量库轻量迁移：CREATE TABLE IF NOT EXISTS 不会给旧表补列，
 * 这里在 SQL 初始化脚本执行后补齐小版本新增字段。
 */
@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
public class SchemaMigration implements ApplicationRunner {

    private final DataSource dataSource;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            addColumnIfMissing(statement, "sys_user", "vault_goal",
                    "ALTER TABLE sys_user ADD COLUMN vault_goal DECIMAL(10, 2) NOT NULL DEFAULT 1000.00");
            addColumnIfMissing(statement, "sys_user", "role",
                    "ALTER TABLE sys_user ADD COLUMN role INTEGER NOT NULL DEFAULT 0");
            // 存量 VARCHAR 角色（USER/ADMIN）统一迁移为 0/1，仅更新非 0/1 行避免每次启动全表改写
            statement.executeUpdate(
                    "UPDATE sys_user SET role = CASE WHEN UPPER(role) = 'ADMIN' OR role = 1 OR role = '1' THEN 1 ELSE 0 END "
                            + "WHERE role IS NULL OR role NOT IN (0, 1)");
            addColumnIfMissing(statement, "sys_user", "status",
                    "ALTER TABLE sys_user ADD COLUMN status INTEGER NOT NULL DEFAULT 1");
            addColumnIfMissing(statement, "sys_user", "last_active_at",
                    "ALTER TABLE sys_user ADD COLUMN last_active_at DATETIME DEFAULT NULL");
            addColumnIfMissing(statement, "sys_user", "active_days",
                    "ALTER TABLE sys_user ADD COLUMN active_days INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(statement, "sys_user", "streak_days",
                    "ALTER TABLE sys_user ADD COLUMN streak_days INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(statement, "sys_user", "token_version",
                    "ALTER TABLE sys_user ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0");
            try {
                statement.execute(
                        "CREATE UNIQUE INDEX IF NOT EXISTS uk_username_lower ON sys_user (LOWER(username))");
            } catch (SQLException indexError) {
                log.warn("Failed to ensure unique index sys_user(LOWER(username))", indexError);
            }
            addColumnIfMissing(statement, "biz_vault_record", "goal_id",
                    "ALTER TABLE biz_vault_record ADD COLUMN goal_id INTEGER DEFAULT NULL");
            addColumnIfMissing(statement, "biz_ai_config", "use_default",
                    "ALTER TABLE biz_ai_config ADD COLUMN use_default INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(statement, "biz_record", "mood_tag",
                    "ALTER TABLE biz_record ADD COLUMN mood_tag TEXT DEFAULT NULL");
            addColumnIfMissing(statement, "biz_record", "receipt_path",
                    "ALTER TABLE biz_record ADD COLUMN receipt_path TEXT DEFAULT NULL");
            addColumnIfMissing(statement, "biz_record", "deleted",
                    "ALTER TABLE biz_record ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(statement, "biz_record", "deleted_at",
                    "ALTER TABLE biz_record ADD COLUMN deleted_at TEXT DEFAULT NULL");
            try {
                statement.execute(
                        "CREATE INDEX IF NOT EXISTS idx_user_deleted_date ON biz_record (user_id, deleted, record_date)");
            } catch (SQLException indexError) {
                log.warn("Failed to ensure index biz_record(user_id, deleted, record_date)", indexError);
            }
            addColumnIfMissing(statement, "biz_category", "user_id",
                    "ALTER TABLE biz_category ADD COLUMN user_id INTEGER DEFAULT NULL");
            addColumnIfMissing(statement, "biz_category", "is_system",
                    "ALTER TABLE biz_category ADD COLUMN is_system INTEGER NOT NULL DEFAULT 0");
            statement.executeUpdate(
                    "UPDATE biz_category SET is_system = 1 WHERE id <= 13 AND user_id IS NULL AND is_system = 0");
            try {
                statement.execute(
                        "CREATE INDEX IF NOT EXISTS idx_category_user_type_sort ON biz_category (user_id, type, sort_order)");
            } catch (SQLException indexError) {
                log.warn("Failed to ensure index biz_category(user_id, type, sort_order)", indexError);
            }
            try {
                statement.execute(
                        "CREATE INDEX IF NOT EXISTS idx_vault_user_goal ON biz_vault_record (user_id, goal_id)");
            } catch (SQLException indexError) {
                log.warn("Failed to ensure index biz_vault_record(user_id, goal_id)", indexError);
            }
            statement.execute(
                    "CREATE TABLE IF NOT EXISTS sys_ai_default_config ("
                            + "id INTEGER PRIMARY KEY, "
                            + "enabled INTEGER NOT NULL DEFAULT 0, "
                            + "base_url TEXT NOT NULL DEFAULT '', "
                            + "api_key TEXT NOT NULL DEFAULT '', "
                            + "model_name TEXT NOT NULL DEFAULT '', "
                            + "updated_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))"
                            + ")");
            statement.execute(
                    "CREATE TABLE IF NOT EXISTS sys_user_notice ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "user_id INTEGER NOT NULL, "
                            + "content TEXT NOT NULL, "
                            + "is_read INTEGER NOT NULL DEFAULT 0, "
                            + "created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime')), "
                            + "CONSTRAINT fk_user_notice_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE CASCADE"
                            + ")");
            statement.execute(
                    "CREATE INDEX IF NOT EXISTS idx_user_notice_unread ON sys_user_notice (user_id, is_read)");
            runForeignKeyCheck(statement);
        }
    }

    private void runForeignKeyCheck(Statement statement) {
        try (ResultSet rs = statement.executeQuery("PRAGMA foreign_key_check")) {
            int violations = 0;
            String firstSample = null;
            while (rs.next()) {
                violations++;
                if (firstSample == null) {
                    firstSample = String.format("table=%s, rowid=%s, parent=%s, fkid=%s",
                            rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4));
                }
            }
            if (violations == 0) {
                log.info("SQLite PRAGMA foreign_key_check passed (0 violations)");
            } else {
                log.warn("SQLite PRAGMA foreign_key_check detected {} violation(s); first: {}",
                        violations, firstSample);
            }
        } catch (SQLException e) {
            log.warn("Skipped PRAGMA foreign_key_check (not SQLite or unavailable): {}", e.getMessage());
        }
    }

    private void addColumnIfMissing(Statement statement, String table, String column, String ddl) {
        try (ResultSet ignored = statement.executeQuery(
                "SELECT " + column + " FROM " + table + " WHERE 1 = 0")) {
            return;
        } catch (SQLException missingColumn) {
            try {
                statement.execute(ddl);
                log.info("Added missing column {}.{}", table, column);
            } catch (SQLException e) {
                throw new IllegalStateException(
                        "Failed to add missing column " + table + "." + column, e);
            }
        }
    }
}
