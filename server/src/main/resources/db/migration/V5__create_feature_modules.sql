-- V5: feature modules (T08B / FEATURES): moments, music, games, albums with photos,
-- projects and the profile singleton. V1-V4 are intentionally left untouched.
CREATE TABLE moment (
    id BIGINT NOT NULL AUTO_INCREMENT,
    text VARCHAR(5000) NOT NULL,
    images JSON NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    published BOOLEAN NOT NULL DEFAULT FALSE,
    published_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_moment_public (published, published_at, id),
    KEY idx_moment_order (sort_order, created_at, id),
    CONSTRAINT chk_moment_sort_order CHECK (sort_order >= 0),
    CONSTRAINT chk_moment_published_at CHECK (published = FALSE OR published_at IS NOT NULL)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE music (
    id BIGINT NOT NULL AUTO_INCREMENT,
    title VARCHAR(150) NOT NULL,
    artist VARCHAR(150) NOT NULL,
    album VARCHAR(150) NOT NULL DEFAULT '',
    cover VARCHAR(255) NOT NULL DEFAULT '',
    audio_url VARCHAR(500) NOT NULL DEFAULT '',
    external_url VARCHAR(500) NOT NULL DEFAULT '',
    sort_order INT NOT NULL DEFAULT 0,
    published BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_music_public (published, sort_order, created_at, id),
    KEY idx_music_order (sort_order, created_at, id),
    CONSTRAINT chk_music_sort_order CHECK (sort_order >= 0),
    CONSTRAINT chk_music_source CHECK (audio_url <> '' OR external_url <> '')
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE game (
    id BIGINT NOT NULL AUTO_INCREMENT,
    title VARCHAR(150) NOT NULL,
    cover VARCHAR(255) NOT NULL DEFAULT '',
    description VARCHAR(5000) NOT NULL DEFAULT '',
    play_status VARCHAR(16) NOT NULL,
    rating DECIMAL(3, 1) NULL,
    hours DECIMAL(7, 1) NOT NULL,
    review VARCHAR(5000) NOT NULL DEFAULT '',
    steam_app_id VARCHAR(32) NULL,
    sort_order INT NOT NULL DEFAULT 0,
    published BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_game_public (published, sort_order, created_at, id),
    KEY idx_game_order (sort_order, created_at, id),
    CONSTRAINT chk_game_sort_order CHECK (sort_order >= 0),
    CONSTRAINT chk_game_play_status CHECK (play_status IN ('WISHLIST', 'PLAYING', 'COMPLETED', 'PAUSED', 'DROPPED')),
    CONSTRAINT chk_game_rating CHECK (rating IS NULL OR (rating >= 0 AND rating <= 10)),
    CONSTRAINT chk_game_hours CHECK (hours >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE album (
    id BIGINT NOT NULL AUTO_INCREMENT,
    title VARCHAR(150) NOT NULL,
    description VARCHAR(5000) NOT NULL DEFAULT '',
    cover VARCHAR(255) NOT NULL DEFAULT '',
    sort_order INT NOT NULL DEFAULT 0,
    published BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_album_public (published, sort_order, created_at, id),
    KEY idx_album_order (sort_order, created_at, id),
    CONSTRAINT chk_album_sort_order CHECK (sort_order >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE album_photo (
    id BIGINT NOT NULL AUTO_INCREMENT,
    album_id BIGINT NOT NULL,
    image VARCHAR(255) NOT NULL,
    caption VARCHAR(500) NOT NULL DEFAULT '',
    width INT NOT NULL,
    height INT NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    published BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_album_photo_album (album_id, sort_order, created_at, id),
    KEY idx_album_photo_public (published, sort_order, created_at, id),
    CONSTRAINT fk_album_photo_album FOREIGN KEY (album_id) REFERENCES album (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_album_photo_sort_order CHECK (sort_order >= 0),
    CONSTRAINT chk_album_photo_dimensions CHECK (width > 0 AND height > 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE project (
    id BIGINT NOT NULL AUTO_INCREMENT,
    title VARCHAR(150) NOT NULL,
    cover VARCHAR(255) NOT NULL DEFAULT '',
    description VARCHAR(5000) NOT NULL DEFAULT '',
    tech_stack JSON NOT NULL,
    repo_url VARCHAR(500) NOT NULL DEFAULT '',
    demo_url VARCHAR(500) NOT NULL DEFAULT '',
    status VARCHAR(16) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    published BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_project_public (published, sort_order, created_at, id),
    KEY idx_project_order (sort_order, created_at, id),
    CONSTRAINT chk_project_sort_order CHECK (sort_order >= 0),
    CONSTRAINT chk_project_status CHECK (status IN ('PLANNED', 'ACTIVE', 'COMPLETED', 'ARCHIVED'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE profile (
    id TINYINT NOT NULL,
    intro VARCHAR(5000) NOT NULL,
    avatar VARCHAR(255) NOT NULL,
    socials JSON NOT NULL,
    tech_stack JSON NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT chk_profile_single_row CHECK (id = 1)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO profile (id, intro, avatar, socials, tech_stack, updated_at)
VALUES (1, '', '', JSON_ARRAY(), JSON_ARRAY(), UTC_TIMESTAMP(3));
