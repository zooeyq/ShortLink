-- MySQL 8.0.16 或以上版本。
-- 执行前请先选择目标数据库。
CREATE TABLE IF NOT EXISTS short_link (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '创建人ID，对应app_user.id',
    short_code VARCHAR(16)
        CHARACTER SET ascii COLLATE ascii_bin
        NOT NULL COMMENT '短码，区分大小写',
    original_url TEXT NOT NULL COMMENT '原始网址',
    remark VARCHAR(100) DEFAULT NULL COMMENT '用途备注',
    enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用：0禁用，1启用',
    expires_at DATETIME DEFAULT NULL COMMENT '过期时间，NULL表示长期有效',
    group_id BIGINT DEFAULT NULL COMMENT '所属分组ID，NULL表示未分组',
    deleted_at DATETIME DEFAULT NULL COMMENT '移入回收站时间，NULL表示未删除',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        COMMENT '创建时间',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',

    PRIMARY KEY (id),
    UNIQUE KEY uk_short_code (short_code),
    KEY idx_short_link_user_id (user_id),
    KEY idx_short_link_user_deleted (user_id, deleted_at, id),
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

CREATE TABLE IF NOT EXISTS link_group (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '分组ID',
    user_id BIGINT NOT NULL COMMENT '创建人ID，对应app_user.id',
    name VARCHAR(32) NOT NULL COMMENT '分组名称',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序序号，越小越靠前',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',

    PRIMARY KEY (id),
    UNIQUE KEY uk_link_group_user_name (user_id, name),
    KEY idx_link_group_user_sort (user_id, sort_order, id)
) ENGINE = InnoDB
  DEFAULT CHARACTER SET = utf8mb4
  COMMENT = '短链接分组表';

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

CREATE TABLE IF NOT EXISTS link_access_log (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '访问记录ID',
    link_id BIGINT NOT NULL COMMENT '短链接ID',
    accessed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '访问时间',
    referrer VARCHAR(512) DEFAULT NULL COMMENT '来源页面',
    user_agent VARCHAR(512) DEFAULT NULL COMMENT '访问客户端',
    visitor_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin DEFAULT NULL
        COMMENT '按自然日加盐的匿名访客标识',
    device VARCHAR(16) DEFAULT NULL COMMENT '设备类型',
    browser VARCHAR(32) DEFAULT NULL COMMENT '浏览器',
    os VARCHAR(32) DEFAULT NULL COMMENT '操作系统',
    source VARCHAR(64) DEFAULT NULL COMMENT '来源站点或直接访问',
    PRIMARY KEY (id),
    KEY idx_link_access_link_time (link_id, accessed_at),
    KEY idx_link_access_visitor (link_id, visitor_hash, accessed_at),
    CONSTRAINT fk_link_access_log_link FOREIGN KEY (link_id)
        REFERENCES short_link (id) ON DELETE CASCADE
) ENGINE = InnoDB
  DEFAULT CHARACTER SET = utf8mb4
  COMMENT = '短链接访问记录表';

-- 从第一版数据库原地升级：补齐分组、回收站和访问画像字段。
SET @add_remark_sql = IF(
    (SELECT COUNT(*) FROM information_schema.COLUMNS
     WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'short_link' AND COLUMN_NAME = 'remark') = 0,
    'ALTER TABLE short_link ADD COLUMN remark VARCHAR(100) DEFAULT NULL COMMENT ''用途备注''',
    'SELECT 1'
);
PREPARE add_remark_stmt FROM @add_remark_sql;
EXECUTE add_remark_stmt;
DEALLOCATE PREPARE add_remark_stmt;

SET @add_group_id_sql = IF(
    (SELECT COUNT(*) FROM information_schema.COLUMNS
     WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'short_link' AND COLUMN_NAME = 'group_id') = 0,
    'ALTER TABLE short_link ADD COLUMN group_id BIGINT DEFAULT NULL COMMENT ''所属分组ID，NULL表示未分组'' AFTER expires_at',
    'SELECT 1'
);
PREPARE add_group_id_stmt FROM @add_group_id_sql;
EXECUTE add_group_id_stmt;
DEALLOCATE PREPARE add_group_id_stmt;

SET @add_deleted_at_sql = IF(
    (SELECT COUNT(*) FROM information_schema.COLUMNS
     WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'short_link' AND COLUMN_NAME = 'deleted_at') = 0,
    'ALTER TABLE short_link ADD COLUMN deleted_at DATETIME DEFAULT NULL COMMENT ''移入回收站时间，NULL表示未删除'' AFTER group_id',
    'SELECT 1'
);
PREPARE add_deleted_at_stmt FROM @add_deleted_at_sql;
EXECUTE add_deleted_at_stmt;
DEALLOCATE PREPARE add_deleted_at_stmt;

SET @add_user_deleted_index_sql = IF(
    (SELECT COUNT(*) FROM information_schema.STATISTICS
     WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'short_link' AND INDEX_NAME = 'idx_short_link_user_deleted') = 0,
    'ALTER TABLE short_link ADD INDEX idx_short_link_user_deleted (user_id, deleted_at, id)',
    'SELECT 1'
);
PREPARE add_user_deleted_index_stmt FROM @add_user_deleted_index_sql;
EXECUTE add_user_deleted_index_stmt;
DEALLOCATE PREPARE add_user_deleted_index_stmt;

SET @add_visitor_hash_sql = IF(
    (SELECT COUNT(*) FROM information_schema.COLUMNS
     WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'link_access_log' AND COLUMN_NAME = 'visitor_hash') = 0,
    'ALTER TABLE link_access_log ADD COLUMN visitor_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin DEFAULT NULL COMMENT ''按自然日加盐的匿名访客标识'' AFTER user_agent',
    'SELECT 1'
);
PREPARE add_visitor_hash_stmt FROM @add_visitor_hash_sql;
EXECUTE add_visitor_hash_stmt;
DEALLOCATE PREPARE add_visitor_hash_stmt;

SET @add_device_sql = IF(
    (SELECT COUNT(*) FROM information_schema.COLUMNS
     WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'link_access_log' AND COLUMN_NAME = 'device') = 0,
    'ALTER TABLE link_access_log ADD COLUMN device VARCHAR(16) DEFAULT NULL COMMENT ''设备类型'' AFTER visitor_hash',
    'SELECT 1'
);
PREPARE add_device_stmt FROM @add_device_sql;
EXECUTE add_device_stmt;
DEALLOCATE PREPARE add_device_stmt;

SET @add_browser_sql = IF(
    (SELECT COUNT(*) FROM information_schema.COLUMNS
     WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'link_access_log' AND COLUMN_NAME = 'browser') = 0,
    'ALTER TABLE link_access_log ADD COLUMN browser VARCHAR(32) DEFAULT NULL COMMENT ''浏览器'' AFTER device',
    'SELECT 1'
);
PREPARE add_browser_stmt FROM @add_browser_sql;
EXECUTE add_browser_stmt;
DEALLOCATE PREPARE add_browser_stmt;

SET @add_os_sql = IF(
    (SELECT COUNT(*) FROM information_schema.COLUMNS
     WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'link_access_log' AND COLUMN_NAME = 'os') = 0,
    'ALTER TABLE link_access_log ADD COLUMN os VARCHAR(32) DEFAULT NULL COMMENT ''操作系统'' AFTER browser',
    'SELECT 1'
);
PREPARE add_os_stmt FROM @add_os_sql;
EXECUTE add_os_stmt;
DEALLOCATE PREPARE add_os_stmt;

SET @add_source_sql = IF(
    (SELECT COUNT(*) FROM information_schema.COLUMNS
     WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'link_access_log' AND COLUMN_NAME = 'source') = 0,
    'ALTER TABLE link_access_log ADD COLUMN source VARCHAR(64) DEFAULT NULL COMMENT ''来源站点或直接访问'' AFTER os',
    'SELECT 1'
);
PREPARE add_source_stmt FROM @add_source_sql;
EXECUTE add_source_stmt;
DEALLOCATE PREPARE add_source_stmt;

SET @add_access_visitor_index_sql = IF(
    (SELECT COUNT(*) FROM information_schema.STATISTICS
     WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'link_access_log' AND INDEX_NAME = 'idx_link_access_visitor') = 0,
    'ALTER TABLE link_access_log ADD INDEX idx_link_access_visitor (link_id, visitor_hash, accessed_at)',
    'SELECT 1'
);
PREPARE add_access_visitor_index_stmt FROM @add_access_visitor_index_sql;
EXECUTE add_access_visitor_index_stmt;
DEALLOCATE PREPARE add_access_visitor_index_stmt;
