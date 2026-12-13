-- 说明：本文件为 CountDiary 唯一数据模型标准（MySQL 8.0 兼容版）。
-- 当前项目默认使用 SQLite 零配置运行（对应脚本见 backend/src/main/resources/db/schema-sqlite.sql 与 data-sqlite.sql），
-- 如需切换至 MySQL 8.0，请导入本脚本并修改 backend/src/main/resources/application.yml 中的数据源配置。

CREATE DATABASE IF NOT EXISTS `student_ledger` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE `student_ledger`;

-- 存量库升级（MySQL 不会因建表脚本自动补列）：
-- ALTER TABLE `sys_user` ADD COLUMN `vault_goal` DECIMAL(10, 2) NOT NULL DEFAULT 1000.00 COMMENT '小金库心愿目标金额（旧版单目标，已迁移至 biz_vault_goal，仅保留兼容）';
-- ALTER TABLE `biz_vault_record` ADD COLUMN `goal_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '所属心愿目标ID（存量数据由启动迁移挂到默认目标）';
-- ALTER TABLE `biz_vault_record` ADD KEY `idx_user_goal` (`user_id`, `goal_id`);
-- 多目标升级：新增 biz_vault_goal 表，并为 biz_vault_record 补 goal_id（详见第 4、4.1 节）。
-- ALTER TABLE `sys_user` ADD COLUMN `role` TINYINT NOT NULL DEFAULT 0 COMMENT '角色：0-普通用户，1-管理员';
-- 存量角色升级：UPDATE `sys_user` SET `role` = CASE WHEN `role` IN ('ADMIN', '1') THEN 1 ELSE 0 END;
-- ALTER TABLE `sys_user` MODIFY COLUMN `role` TINYINT NOT NULL DEFAULT 0 COMMENT '角色：0-普通用户，1-管理员';
-- ALTER TABLE `sys_user` ADD COLUMN `status` TINYINT NOT NULL DEFAULT 1 COMMENT '账号状态：1-正常，0-已禁用';
-- ALTER TABLE `sys_user` ADD COLUMN `last_active_at` DATETIME DEFAULT NULL COMMENT '最近活跃时间';
-- ALTER TABLE `sys_user` ADD COLUMN `active_days` INT NOT NULL DEFAULT 0 COMMENT '累计活跃天数';
-- ALTER TABLE `sys_user` ADD COLUMN `streak_days` INT NOT NULL DEFAULT 0 COMMENT '连续记账天数';
-- ALTER TABLE `sys_user` ADD COLUMN `token_version` INT NOT NULL DEFAULT 0 COMMENT '令牌版本：修改密码时+1使旧token失效';
-- ALTER TABLE `biz_record` ADD COLUMN `receipt_path` VARCHAR(255) DEFAULT NULL COMMENT '消费凭证图片相对标识/文件名';
-- ALTER TABLE `biz_record` ADD COLUMN `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '软删除标记：0-正常，1-已在回收站';
-- ALTER TABLE `biz_record` ADD COLUMN `deleted_at` DATETIME DEFAULT NULL COMMENT '移入回收站时间';
-- ALTER TABLE `biz_record` ADD KEY `idx_user_deleted_date` (`user_id`, `deleted`, `record_date`);
-- ALTER TABLE `biz_category` ADD COLUMN `user_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '所属用户ID（NULL表示系统分类，非空表示用户自定义分类）';
-- ALTER TABLE `biz_category` ADD COLUMN `is_system` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否核心内置系统分类：1-内置不可删除，0-可管理';
-- UPDATE `biz_category` SET `is_system` = 1 WHERE `id` <= 13 AND `user_id` IS NULL;
-- ALTER TABLE `biz_category` ADD KEY `idx_category_user_type_sort` (`user_id`, `type`, `sort_order`);
-- 默认管理员由后端 DefaultAdminInitializer 在启动时创建（admin / 123456），密码使用 BCrypt 加密。

-- 1. 用户表
CREATE TABLE `sys_user` (
                            `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                            `username` VARCHAR(32) NOT NULL COMMENT '登录账号（唯一）',
                            `password` VARCHAR(100) NOT NULL COMMENT 'BCrypt加密密码',
                            `nickname` VARCHAR(32) NOT NULL COMMENT '用户昵称',
                            `role` TINYINT NOT NULL DEFAULT 0 COMMENT '角色：0-普通用户，1-管理员',
                            `status` TINYINT NOT NULL DEFAULT 1 COMMENT '账号状态：1-正常，0-已禁用',
                            `last_active_at` DATETIME DEFAULT NULL COMMENT '最近活跃时间',
                            `active_days` INT NOT NULL DEFAULT 0 COMMENT '累计活跃天数',
                            `streak_days` INT NOT NULL DEFAULT 0 COMMENT '连续记账天数',
                            `token_version` INT NOT NULL DEFAULT 0 COMMENT '令牌版本：修改密码时+1使旧token失效',
                            `vault_goal` DECIMAL(10, 2) NOT NULL DEFAULT 1000.00 COMMENT '小金库心愿目标金额',
                            `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                            `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                            PRIMARY KEY (`id`),
                            UNIQUE KEY `uk_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户表';

-- 2. 收支分类表（系统内置 + 用户自定义）
CREATE TABLE `biz_category` (
                                `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                                `user_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '所属用户ID（NULL表示系统分类，非空表示用户自定义分类）',
                                `is_system` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否核心内置系统分类：1-内置不可删除，0-可管理',
                                `name` VARCHAR(20) NOT NULL COMMENT '分类名称',
                                `type` TINYINT NOT NULL COMMENT '收支类型：1-支出，2-收入',
                                `icon` VARCHAR(50) NOT NULL COMMENT '前端图标标识（Lucide图标名）',
                                `color` VARCHAR(16) NOT NULL COMMENT '图表展示十六进制色值',
                                `sort_order` INT NOT NULL DEFAULT 0 COMMENT '排序权重（升序）',
                                PRIMARY KEY (`id`),
                                KEY `idx_type_sort` (`type`, `sort_order`),
                                KEY `idx_category_user_type_sort` (`user_id`, `type`, `sort_order`),
                                CONSTRAINT `fk_category_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='收支分类表（系统与自定义）';

-- 3. 账单流水表（核心事实表）
CREATE TABLE `biz_record` (
                              `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                              `user_id` BIGINT UNSIGNED NOT NULL COMMENT '所属用户ID',
                              `category_id` BIGINT UNSIGNED NOT NULL COMMENT '关联分类ID',
                              `type` TINYINT NOT NULL COMMENT '收支类型（冗余字段加速统计）：1-支出，2-收入',
                              `amount` DECIMAL(10, 2) NOT NULL COMMENT '金额（必须大于0）',
                              `record_date` DATE NOT NULL COMMENT '实际消费/入账日期（统计口径依据）',
                              `remark` VARCHAR(200) DEFAULT '' COMMENT '消费备注',
                              `mood_tag` VARCHAR(16) DEFAULT NULL COMMENT '消费标签：刚需/社交/犒劳/冲动',
                              `receipt_path` VARCHAR(255) DEFAULT NULL COMMENT '消费凭证图片相对标识/文件名',
                              `source` TINYINT NOT NULL DEFAULT 0 COMMENT '录入来源：0-手动录入，1-固定模板生成，2-AI助手记账，3-Excel导入',
                              `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '软删除标记：0-正常，1-已在回收站',
                              `deleted_at` DATETIME DEFAULT NULL COMMENT '移入回收站时间',
                              `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                              `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                              PRIMARY KEY (`id`),
                              KEY `idx_user_date_type` (`user_id`, `record_date`, `type`),
                              KEY `idx_user_deleted_date` (`user_id`, `deleted`, `record_date`),
                              KEY `idx_user_category` (`user_id`, `category_id`),
                              CONSTRAINT `fk_record_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE CASCADE,
                              CONSTRAINT `fk_record_category` FOREIGN KEY (`category_id`) REFERENCES `biz_category` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='账单流水表';

-- 4. 小金库心愿目标表（母表：每个目标对应一个独立子账本）
CREATE TABLE `biz_vault_goal` (
                                  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                                  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '所属用户ID',
                                  `name` VARCHAR(32) NOT NULL COMMENT '目标名称（如：买 iPad、旅行基金、应急金）',
                                  `target_amount` DECIMAL(10, 2) NOT NULL COMMENT '目标金额（必须大于0）',
                                  `icon` VARCHAR(50) DEFAULT NULL COMMENT '前端图标标识（emoji 或图标名）',
                                  `color` VARCHAR(16) DEFAULT NULL COMMENT '图表展示十六进制色值',
                                  `sort_order` INT NOT NULL DEFAULT 0 COMMENT '排序权重（升序）',
                                  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1-进行中，2-已归档',
                                  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                                  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                                  PRIMARY KEY (`id`),
                                  KEY `idx_user_sort` (`user_id`, `sort_order`),
                                  CONSTRAINT `fk_vault_goal_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='小金库心愿目标表';

-- 4.1 小金库流水表（从表：主从关系 biz_vault_goal 1 : N biz_vault_record）
CREATE TABLE `biz_vault_record` (
                                    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                                    `user_id` BIGINT UNSIGNED NOT NULL COMMENT '所属用户ID',
                                    `goal_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '所属心愿目标ID（存量数据由启动迁移挂到默认目标）',
                                    `type` TINYINT NOT NULL COMMENT '类型：1-存入，2-取出/心愿兑换',
                                    `source_tag` VARCHAR(20) NOT NULL COMMENT '来源标签：兼职奖学金/月末结余转入/红包回血/其他存入/心愿支取',
                                    `amount` DECIMAL(10, 2) NOT NULL COMMENT '金额（必须大于0）',
                                    `record_date` DATE NOT NULL COMMENT '发生日期',
                                    `transfer_month` CHAR(7) DEFAULT NULL COMMENT '月末结余转入月份（YYYY-MM），用于幂等防重',
                                    `remark` VARCHAR(200) DEFAULT '' COMMENT '备注',
                                    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                                    PRIMARY KEY (`id`),
                                    KEY `idx_user_date` (`user_id`, `record_date`),
                                    KEY `idx_user_goal` (`user_id`, `goal_id`),
                                    UNIQUE KEY `uk_user_transfer_month` (`user_id`, `transfer_month`),
                                    CONSTRAINT `fk_vault_record_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE CASCADE,
                                    CONSTRAINT `fk_vault_record_goal` FOREIGN KEY (`goal_id`) REFERENCES `biz_vault_goal` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='小金库流水表';

-- 5. 月度总预算表（即每月生活费额度）
CREATE TABLE `biz_budget` (
                              `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                              `user_id` BIGINT UNSIGNED NOT NULL COMMENT '所属用户ID',
                              `target_month` CHAR(7) NOT NULL COMMENT '目标月份，格式：YYYY-MM',
                              `amount` DECIMAL(10, 2) NOT NULL COMMENT '月度预算总金额',
                              `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                              `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                              PRIMARY KEY (`id`),
                              UNIQUE KEY `uk_user_month` (`user_id`, `target_month`),
                              CONSTRAINT `fk_budget_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='月度总预算表';

-- 6. 周期性固定支出模板表
CREATE TABLE `biz_recurring_template` (
                                          `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                                          `user_id` BIGINT UNSIGNED NOT NULL COMMENT '所属用户ID',
                                          `category_id` BIGINT UNSIGNED NOT NULL COMMENT '关联支出分类ID',
                                          `title` VARCHAR(50) NOT NULL COMMENT '固定支出名称（如：校园网月租、话费）',
                                          `amount` DECIMAL(10, 2) NOT NULL COMMENT '固定金额',
                                          `billing_day` TINYINT NOT NULL COMMENT '每月扣款日（1-31）',
                                          `auto_generate` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否开启定时自动入账：0-仅手动触发，1-自动生成',
                                          `last_generated_month` CHAR(7) DEFAULT NULL COMMENT '最近一次自动生成月份（YYYY-MM，用于定时任务幂等防重）',
                                          `remark` VARCHAR(200) DEFAULT '' COMMENT '默认备注',
                                          `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                                          `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                                          PRIMARY KEY (`id`),
                                          KEY `idx_auto_day` (`auto_generate`, `billing_day`),
                                          KEY `idx_user` (`user_id`),
                                          CONSTRAINT `fk_template_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE CASCADE,
                                          CONSTRAINT `fk_template_category` FOREIGN KEY (`category_id`) REFERENCES `biz_category` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='周期性固定支出模板表';

-- 7. AI 月度消费诊断报告存档表
CREATE TABLE `biz_ai_report` (
                                 `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                                 `user_id` BIGINT UNSIGNED NOT NULL COMMENT '所属用户ID',
                                 `target_month` CHAR(7) NOT NULL COMMENT '诊断月份，格式：YYYY-MM',
                                 `content` TEXT NOT NULL COMMENT 'AI生成的Markdown格式诊断报告',
                                 `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '生成时间',
                                 PRIMARY KEY (`id`),
                                 KEY `idx_user_month` (`user_id`, `target_month`),
                                 CONSTRAINT `fk_report_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI月度消费诊断报告表';

-- 8. 用户自定义 AI 模型配置表（BYOK / 主动选用系统默认）
CREATE TABLE `biz_ai_config` (
                                 `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                                 `user_id` BIGINT UNSIGNED NOT NULL COMMENT '所属用户ID',
                                 `use_default` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否主动选用全站默认配置：1-选用，0-个人配置',
                                 `base_url` VARCHAR(255) NOT NULL DEFAULT 'https://api.deepseek.com/v1' COMMENT 'OpenAI兼容接口地址',
                                 `api_key` VARCHAR(255) NOT NULL DEFAULT '' COMMENT 'API密钥',
                                 `model_name` VARCHAR(100) NOT NULL DEFAULT 'deepseek-chat' COMMENT '选定的模型标识',
                                 `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                                 `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                                 PRIMARY KEY (`id`),
                                 UNIQUE KEY `uk_user_id` (`user_id`),
                                 CONSTRAINT `fk_ai_config_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户AI模型配置表';

-- 9. 全站默认 AI 模型配置表（管理员统一维护，加密存储密钥）
CREATE TABLE `sys_ai_default_config` (
                                         `id` BIGINT UNSIGNED NOT NULL COMMENT '固定主键 1',
                                         `enabled` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否启用全站默认：1-启用，0-停用',
                                         `base_url` VARCHAR(255) NOT NULL DEFAULT '' COMMENT 'OpenAI兼容接口地址',
                                         `api_key` VARCHAR(255) NOT NULL DEFAULT '' COMMENT 'AES-GCM加密后的API密钥',
                                         `model_name` VARCHAR(100) NOT NULL DEFAULT '' COMMENT '默认模型标识',
                                         `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                                         PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='全站默认AI模型配置表';

-- 10. 管理员定向用户通知表
CREATE TABLE `sys_user_notice` (
                                   `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                                   `user_id` BIGINT UNSIGNED NOT NULL COMMENT '接收用户ID',
                                   `content` VARCHAR(500) NOT NULL COMMENT '通知正文',
                                   `is_read` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已读：0-未读，1-已读',
                                   `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发送时间',
                                   PRIMARY KEY (`id`),
                                   KEY `idx_user_notice_unread` (`user_id`, `is_read`),
                                   CONSTRAINT `fk_user_notice_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='管理员定向用户通知表';

-- 初始化 13 项内置全覆盖分类（user_id 为 NULL，is_system = 1）
INSERT INTO `biz_category` (`id`, `user_id`, `is_system`, `name`, `type`, `icon`, `color`, `sort_order`) VALUES
                                                                                     (1,  NULL, 1, '餐饮美食', 1, 'Utensils',      '#FF6B6B', 1),
                                                                                     (2,  NULL, 1, '零食饮料', 1, 'Coffee',        '#FFA94D', 2),
                                                                                     (3,  NULL, 1, '交通出行', 1, 'Bus',           '#4DABF7', 3),
                                                                                     (4,  NULL, 1, '学习资料', 1, 'BookOpen',      '#5C7CFA', 4),
                                                                                     (5,  NULL, 1, '生活日用', 1, 'ShoppingBag',   '#20C997', 5),
                                                                                     (6,  NULL, 1, '休闲娱乐', 1, 'Gamepad2',      '#9775FA', 6),
                                                                                     (7,  NULL, 1, '服饰美妆', 1, 'Shirt',         '#F06595', 7),
                                                                                     (8,  NULL, 1, '医疗健康', 1, 'HeartPulse',    '#FF8787', 8),
                                                                                     (9,  NULL, 1, '人情社交', 1, 'Users',         '#FCC419', 9),
                                                                                     (10, NULL, 1, '其他支出', 1, 'MoreHorizontal','#868E96', 10),
                                                                                     (11, NULL, 1, '生活费',   2, 'Wallet',        '#2B8A3E', 1),
                                                                                     (12, NULL, 1, '兼职奖学金',2, 'Award',        '#0CA678', 2),
                                                                                     (13, NULL, 1, '其他收入', 2, 'PlusCircle',    '#37B24D', 3);