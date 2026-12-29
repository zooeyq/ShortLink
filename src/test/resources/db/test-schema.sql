CREATE TABLE IF NOT EXISTS short_link (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    short_code VARCHAR(16) NOT NULL UNIQUE,
    original_url TEXT NOT NULL,
    remark VARCHAR(100) DEFAULT NULL,
    enabled TINYINT NOT NULL DEFAULT 1 CHECK (enabled IN (0, 1)),
    expires_at TIMESTAMP,
    group_id BIGINT,
    deleted_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_short_link_user_id ON short_link(user_id);
CREATE INDEX IF NOT EXISTS idx_short_link_user_deleted ON short_link(user_id, deleted_at, id);

CREATE TABLE IF NOT EXISTS link_group (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    name VARCHAR(32) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_link_group_user_name UNIQUE (user_id, name)
);
CREATE INDEX IF NOT EXISTS idx_link_group_user_sort ON link_group(user_id, sort_order, id);

CREATE TABLE IF NOT EXISTS link_access_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    link_id BIGINT NOT NULL,
    accessed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    referrer VARCHAR(512),
    user_agent VARCHAR(512),
    visitor_hash VARCHAR(64),
    device VARCHAR(16),
    browser VARCHAR(32),
    os VARCHAR(32),
    source VARCHAR(64),
    CONSTRAINT fk_link_access_log_link FOREIGN KEY (link_id) REFERENCES short_link(id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_link_access_link_time ON link_access_log(link_id, accessed_at);
CREATE INDEX IF NOT EXISTS idx_link_access_visitor ON link_access_log(link_id, visitor_hash, accessed_at);

CREATE TABLE IF NOT EXISTS app_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(64) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    nickname VARCHAR(64),
    status TINYINT NOT NULL DEFAULT 0 CHECK (status IN (0, 1)),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);
INSERT INTO app_user (id, username, password_hash, nickname, status)
SELECT 1, 'testuser',
       'pbkdf2_sha256$600000$U2hvcnRMaW5rVGVzdDAxIQ==$hSJSUSJASsumHMPxpMdqmrdKIpTC6SxY0s/7QVrEYwo=',
       '测试用户', 0
WHERE NOT EXISTS (SELECT 1 FROM app_user WHERE username = 'testuser');
