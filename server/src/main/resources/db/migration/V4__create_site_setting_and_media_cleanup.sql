-- V4: site settings (single row with optimistic revision) and deferred media cleanup records
-- (T07S / BACKOFFICE). V1, V2 and V3 are intentionally left untouched.
CREATE TABLE site_setting (
    id TINYINT NOT NULL,
    revision BIGINT NOT NULL,
    name VARCHAR(40) NOT NULL,
    logo VARCHAR(255) NOT NULL,
    avatar VARCHAR(255) NOT NULL,
    signature VARCHAR(200) NOT NULL,
    backgrounds JSON NOT NULL,
    accent CHAR(7) NOT NULL,
    font VARCHAR(16) NOT NULL,
    opacity SMALLINT NOT NULL,
    blur SMALLINT NOT NULL,
    motion BOOLEAN NOT NULL,
    particles BOOLEAN NOT NULL,
    navigation JSON NOT NULL,
    modules JSON NOT NULL,
    socials JSON NOT NULL,
    footer VARCHAR(200) NOT NULL,
    player JSON NOT NULL,
    seo JSON NOT NULL,
    announcement VARCHAR(500) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT chk_site_setting_single_row CHECK (id = 1),
    CONSTRAINT chk_site_setting_revision CHECK (revision >= 0),
    CONSTRAINT chk_site_setting_accent CHECK (CHAR_LENGTH(accent) = 7),
    CONSTRAINT chk_site_setting_font CHECK (font IN ('system', 'serif', 'sans')),
    CONSTRAINT chk_site_setting_opacity CHECK (opacity BETWEEN 40 AND 100),
    CONSTRAINT chk_site_setting_blur CHECK (blur BETWEEN 0 AND 32)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO site_setting (
    id, revision, name, logo, avatar, signature, backgrounds, accent, font,
    opacity, blur, motion, particles, navigation, modules, socials, footer,
    player, seo, announcement, updated_at
) VALUES (
    1, 0, '个人博客', '', '', '愿每一次到站，都有故事可写。', JSON_OBJECT(), '#9381C9', 'system',
    80, 16, TRUE, TRUE,
    JSON_ARRAY('home', 'articles', 'categories', 'tags', 'archives'),
    JSON_ARRAY('latest', 'categories', 'archives'),
    JSON_ARRAY(), '', JSON_OBJECT('enabled', TRUE, 'volume', 50),
    JSON_OBJECT('title', '', 'description', ''), '', UTC_TIMESTAMP(3)
);

-- Durable outbox for media object deletion. A row is written in the same transaction that
-- deletes the media metadata, so a committed delete whose object cleanup fails (or a crash
-- before cleanup) always leaves a recoverable record that startup/retry can process.
CREATE TABLE media_cleanup_task (
    id BIGINT NOT NULL AUTO_INCREMENT,
    storage_key CHAR(32) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    last_error VARCHAR(255) NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_media_cleanup_storage_key (storage_key),
    CONSTRAINT chk_media_cleanup_storage_key CHECK (CHAR_LENGTH(storage_key) = 32),
    CONSTRAINT chk_media_cleanup_attempts CHECK (attempts >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
