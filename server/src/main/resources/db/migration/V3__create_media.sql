-- V3: media metadata for locally stored normalized images (T07M / BACKOFFICE).
-- V1 and V2 are intentionally left untouched; later changes must be appended as V4+.
CREATE TABLE media (
    id BIGINT NOT NULL AUTO_INCREMENT,
    storage_key CHAR(32) NOT NULL,
    original_name VARCHAR(255) NOT NULL,
    mime_type VARCHAR(32) NOT NULL,
    size_bytes BIGINT NOT NULL,
    width INT NOT NULL,
    height INT NOT NULL,
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_media_storage_key (storage_key),
    KEY idx_media_created (created_at, id),
    KEY idx_media_original_name (original_name),
    CONSTRAINT chk_media_storage_key CHECK (CHAR_LENGTH(storage_key) = 32),
    CONSTRAINT chk_media_mime_type CHECK (mime_type IN ('image/png', 'image/jpeg')),
    CONSTRAINT chk_media_size CHECK (size_bytes > 0 AND size_bytes <= 8388608),
    CONSTRAINT chk_media_dimensions CHECK (
        width >= 1 AND width <= 8192
        AND height >= 1 AND height <= 8192
        AND width * height <= 20000000
    )
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
