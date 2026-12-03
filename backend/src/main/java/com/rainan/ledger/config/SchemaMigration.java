package com.rainan.ledger.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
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
@RequiredArgsConstructor
public class SchemaMigration implements ApplicationRunner {

    private final DataSource dataSource;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            addColumnIfMissing(statement, "sys_user", "vault_goal",
                    "ALTER TABLE sys_user ADD COLUMN vault_goal DECIMAL(10, 2) NOT NULL DEFAULT 1000.00");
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
