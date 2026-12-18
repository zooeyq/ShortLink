-- MySQL 8.0.16 或以上版本。
-- 执行前请先选择目标数据库。
CREATE TABLE IF NOT EXISTS short_link (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '创建人ID，对应app_user.id',
    short_code VARCHAR(16)
        CHARACTER SET ascii COLLATE ascii_bin
        NOT NULL COMMENT '短码，区分大小写',
    original_url TEXT NOT NULL COMMENT '原始网址',
    enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用：0禁用，1启用',
    expires_at DATETIME DEFAULT NULL COMMENT '过期时间，NULL表示长期有效',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        COMMENT '创建时间',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',

    PRIMARY KEY (id),
    UNIQUE KEY uk_short_code (short_code),
    KEY idx_short_link_user_id (user_id),
    CONSTRAINT chk_short_link_enabled CHECK (enabled IN (0, 1))
) ENGINE = InnoDB
  DEFAULT CHARACTER SET = utf8mb4
  COMMENT = '短链接表';

CREATE TABLE IF NOT EXISTS app_user (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    username VARCHAR(64) NOT NULL COMMENT '登录账号，唯一且不区分大小写',
    password_hash VARCHAR(255) NOT NULL COMMENT '密码哈希，禁止存储明文密码',
    nickname VARCHAR(64) DEFAULT NULL COMMENT '昵称，允许重复',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '账号状态：0正常，1禁用',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        COMMENT '创建时间',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',

    PRIMARY KEY (id),
    UNIQUE KEY uk_app_user_username (username),
    CONSTRAINT chk_app_user_status CHECK (status IN (0, 1))
) ENGINE = InnoDB
  DEFAULT CHARACTER SET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '用户表';

-- 开发用初始化账号：Guts，初始密码 Guts@2026!Init，昵称 Guts，状态正常。
-- 哈希格式：pbkdf2_sha256$迭代次数$Base64盐$Base64哈希。
-- 重复执行保留已有账号的密码、昵称和状态。
INSERT INTO app_user (username, password_hash, nickname, status)
SELECT 'Guts',
       'pbkdf2_sha256$600000$kI2eilT5goMhe4r5cl1eHQ==$uCx2sTB8Owpb0qaTv0Zl620C9lWp+d9ZwjYPYDwnmqc=',
       'Guts', 0
WHERE NOT EXISTS (SELECT 1 FROM app_user WHERE username = 'Guts');

-- 本地测试账号：testuser，初始密码 Test@2026!Init，昵称 测试用户，状态正常。
-- 测试和手工联调统一使用该账号，避免占用开发账号 Guts。
INSERT INTO app_user (username, password_hash, nickname, status)
SELECT 'testuser',
       'pbkdf2_sha256$600000$U2hvcnRMaW5rVGVzdDAxIQ==$hSJSUSJASsumHMPxpMdqmrdKIpTC6SxY0s/7QVrEYwo=',
       '测试用户', 0
WHERE NOT EXISTS (SELECT 1 FROM app_user WHERE username = 'testuser');

-- 兼容已有数据库：先补可空字段，回填旧数据后收紧为非空。
SET @add_user_id_sql = IF(
    (SELECT COUNT(*) FROM information_schema.COLUMNS
     WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'short_link' AND COLUMN_NAME = 'user_id') = 0,
    'ALTER TABLE short_link ADD COLUMN user_id BIGINT DEFAULT NULL COMMENT ''创建人ID，对应app_user.id'' AFTER id',
    'SELECT 1'
);
PREPARE add_user_id_stmt FROM @add_user_id_sql;
EXECUTE add_user_id_stmt;
DEALLOCATE PREPARE add_user_id_stmt;

UPDATE short_link
SET user_id = (SELECT id FROM app_user WHERE username = 'Guts'),
    updated_at = updated_at
WHERE user_id IS NULL;

ALTER TABLE short_link
    MODIFY COLUMN user_id BIGINT NOT NULL COMMENT '创建人ID，对应app_user.id';

SET @add_user_index_sql = IF(
    (SELECT COUNT(*) FROM information_schema.STATISTICS
     WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'short_link' AND INDEX_NAME = 'idx_short_link_user_id') = 0,
    'ALTER TABLE short_link ADD INDEX idx_short_link_user_id (user_id)',
    'SELECT 1'
);
PREPARE add_user_index_stmt FROM @add_user_index_sql;
EXECUTE add_user_index_stmt;
DEALLOCATE PREPARE add_user_index_stmt;
