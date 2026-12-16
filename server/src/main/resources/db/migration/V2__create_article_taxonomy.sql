-- V2: article, category, tag and article_tag (T04 / CORE contract).
-- V1 is left untouched; add later changes as V3+ after review.
CREATE TABLE category (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(40) NOT NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_category_name (name)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE tag (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(40) NOT NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tag_name (name)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE article (
    id BIGINT NOT NULL AUTO_INCREMENT,
    slug VARCHAR(120) NOT NULL,
    title VARCHAR(150) NOT NULL,
    excerpt VARCHAR(300) NOT NULL,
    markdown MEDIUMTEXT NOT NULL,
    status VARCHAR(16) NOT NULL,
    category_id BIGINT NULL,
    published_at DATETIME(3) NULL,
    view_count BIGINT NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_article_slug (slug),
    KEY idx_article_status_published (status, published_at, id),
    KEY idx_article_updated (updated_at, id),
    KEY idx_article_category (category_id, status, published_at, id),
    CONSTRAINT fk_article_category FOREIGN KEY (category_id) REFERENCES category (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_article_status CHECK (status IN ('DRAFT', 'PUBLISHED')),
    CONSTRAINT chk_article_published_at CHECK (
        (status = 'PUBLISHED' AND published_at IS NOT NULL)
        OR (status = 'DRAFT' AND published_at IS NULL)
    ),
    CONSTRAINT chk_article_view_count CHECK (view_count >= 0),
    FULLTEXT KEY ft_article_search (title, excerpt, markdown) WITH PARSER ngram
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE article_tag (
    article_id BIGINT NOT NULL,
    tag_id BIGINT NOT NULL,
    PRIMARY KEY (article_id, tag_id),
    KEY idx_article_tag_tag (tag_id, article_id),
    CONSTRAINT fk_article_tag_article FOREIGN KEY (article_id) REFERENCES article (id)
        ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT fk_article_tag_tag FOREIGN KEY (tag_id) REFERENCES tag (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
