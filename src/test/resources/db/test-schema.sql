CREATE TABLE IF NOT EXISTS short_link (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    short_code VARCHAR(16) NOT NULL UNIQUE,
    original_url TEXT NOT NULL,
    enabled TINYINT NOT NULL DEFAULT 1 CHECK (enabled IN (0, 1)),
    expires_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_short_link_user_id ON short_link(user_id);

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
