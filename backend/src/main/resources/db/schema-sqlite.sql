-- SQLite 版表结构，字段/约束与 docs/schema.sql 保持一致。
-- 金额列保留 DECIMAL(10,2) 声明以对齐 MySQL 语义；SQLite 无原生 DECIMAL，精度由 Java BigDecimal + Jackson 保证。
-- 主从关系（用户→账单/分类/预算/模板/诊断/模型配置/通知、目标→小金库流水）已在 DDL 中显式声明外键；
-- SQLite 默认已通过 JDBC URL (foreign_keys=on) 与 Hikari connection-init-sql (PRAGMA foreign_keys = ON) 开启运行时强外键约束。

CREATE TABLE IF NOT EXISTS sys_user (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    username       TEXT    NOT NULL,
    password       TEXT    NOT NULL,
    nickname       TEXT    NOT NULL,
    role           INTEGER NOT NULL DEFAULT 0,
    status         INTEGER NOT NULL DEFAULT 1,
    last_active_at TEXT    DEFAULT NULL,
    active_days    INTEGER NOT NULL DEFAULT 0,
    streak_days    INTEGER NOT NULL DEFAULT 0,
    token_version  INTEGER NOT NULL DEFAULT 0,
    vault_goal     DECIMAL(10, 2) NOT NULL DEFAULT 1000.00,
    created_at     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime'))
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_username ON sys_user (username);
CREATE UNIQUE INDEX IF NOT EXISTS uk_username_lower ON sys_user (LOWER(username));

CREATE TABLE IF NOT EXISTS biz_category (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id    INTEGER DEFAULT NULL,
    is_system  INTEGER NOT NULL DEFAULT 0,
    name       TEXT    NOT NULL,
    type       INTEGER NOT NULL,
    icon       TEXT    NOT NULL,
    color      TEXT    NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT fk_category_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_type_sort ON biz_category (type, sort_order);
-- (user_id, type, sort_order) 索引与内置分类 is_system 标记由 SchemaMigration 在补列后完成，兼容存量库

CREATE TABLE IF NOT EXISTS biz_record (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id    INTEGER NOT NULL,
    category_id INTEGER NOT NULL,
    type       INTEGER NOT NULL,
    amount     DECIMAL(10, 2) NOT NULL,
    record_date TEXT   NOT NULL,
    remark       TEXT    DEFAULT '',
    mood_tag     TEXT    DEFAULT NULL,
    receipt_path TEXT    DEFAULT NULL,
    source       INTEGER NOT NULL DEFAULT 0,
    deleted      INTEGER NOT NULL DEFAULT 0,
    deleted_at   TEXT    DEFAULT NULL,
    created_at   TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at   TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    CONSTRAINT fk_record_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE CASCADE,
    CONSTRAINT fk_record_category FOREIGN KEY (category_id) REFERENCES biz_category (id)
);
CREATE INDEX IF NOT EXISTS idx_user_date_type ON biz_record (user_id, record_date, type);
CREATE INDEX IF NOT EXISTS idx_user_category ON biz_record (user_id, category_id);
-- (user_id, deleted, record_date) 索引由 SchemaMigration 在补列后创建，兼容存量库

CREATE TABLE IF NOT EXISTS biz_vault_goal (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id       INTEGER NOT NULL,
    name          TEXT    NOT NULL,
    target_amount DECIMAL(10, 2) NOT NULL,
    icon          TEXT    DEFAULT NULL,
    color         TEXT    DEFAULT NULL,
    sort_order    INTEGER NOT NULL DEFAULT 0,
    status        INTEGER NOT NULL DEFAULT 1,
    created_at    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    CONSTRAINT fk_vault_goal_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_vault_goal_user ON biz_vault_goal (user_id);

CREATE TABLE IF NOT EXISTS biz_vault_record (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id        INTEGER NOT NULL,
    goal_id        INTEGER DEFAULT NULL,
    type           INTEGER NOT NULL,
    source_tag     TEXT    NOT NULL,
    amount         DECIMAL(10, 2) NOT NULL,
    record_date    TEXT    NOT NULL,
    transfer_month TEXT    DEFAULT NULL,
    remark         TEXT    DEFAULT '',
    created_at     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    CONSTRAINT fk_vault_record_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE CASCADE,
    CONSTRAINT fk_vault_record_goal FOREIGN KEY (goal_id) REFERENCES biz_vault_goal (id)
);
CREATE INDEX IF NOT EXISTS idx_vault_user_date ON biz_vault_record (user_id, record_date);
-- goal_id 索引由 SchemaMigration 在补列后创建，兼容存量库
CREATE UNIQUE INDEX IF NOT EXISTS uk_vault_user_transfer_month ON biz_vault_record (user_id, transfer_month);

CREATE TABLE IF NOT EXISTS biz_budget (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id      INTEGER NOT NULL,
    target_month TEXT    NOT NULL,
    amount       DECIMAL(10, 2) NOT NULL,
    created_at   TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at   TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    CONSTRAINT fk_budget_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE CASCADE
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_user_month ON biz_budget (user_id, target_month);

CREATE TABLE IF NOT EXISTS biz_recurring_template (
    id                   INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id              INTEGER NOT NULL,
    category_id          INTEGER NOT NULL,
    title                TEXT    NOT NULL,
    amount               DECIMAL(10, 2) NOT NULL,
    billing_day          INTEGER NOT NULL,
    auto_generate        INTEGER NOT NULL DEFAULT 1,
    last_generated_month TEXT    DEFAULT NULL,
    remark               TEXT    DEFAULT '',
    created_at           TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at           TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    CONSTRAINT fk_template_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE CASCADE,
    CONSTRAINT fk_template_category FOREIGN KEY (category_id) REFERENCES biz_category (id)
);
CREATE INDEX IF NOT EXISTS idx_auto_day ON biz_recurring_template (auto_generate, billing_day);
CREATE INDEX IF NOT EXISTS idx_template_user ON biz_recurring_template (user_id);

CREATE TABLE IF NOT EXISTS biz_ai_report (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id      INTEGER NOT NULL,
    target_month TEXT    NOT NULL,
    content      TEXT    NOT NULL,
    created_at   TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    CONSTRAINT fk_report_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_report_user_month ON biz_ai_report (user_id, target_month);

CREATE TABLE IF NOT EXISTS biz_ai_config (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id     INTEGER NOT NULL,
    use_default INTEGER NOT NULL DEFAULT 0,
    base_url    TEXT    NOT NULL DEFAULT 'https://api.deepseek.com/v1',
    api_key     TEXT    NOT NULL DEFAULT '',
    model_name  TEXT    NOT NULL DEFAULT 'deepseek-chat',
    created_at  TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    updated_at  TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    CONSTRAINT fk_ai_config_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE CASCADE
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_ai_config_user ON biz_ai_config (user_id);

CREATE TABLE IF NOT EXISTS sys_ai_default_config (
    id         INTEGER PRIMARY KEY,
    enabled    INTEGER NOT NULL DEFAULT 0,
    base_url   TEXT    NOT NULL DEFAULT '',
    api_key    TEXT    NOT NULL DEFAULT '',
    model_name TEXT    NOT NULL DEFAULT '',
    updated_at TEXT    NOT NULL DEFAULT (datetime('now', 'localtime'))
);

CREATE TABLE IF NOT EXISTS sys_user_notice (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id    INTEGER NOT NULL,
    content    TEXT    NOT NULL,
    is_read    INTEGER NOT NULL DEFAULT 0,
    created_at TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    CONSTRAINT fk_user_notice_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_user_notice_unread ON sys_user_notice (user_id, is_read);
