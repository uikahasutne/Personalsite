CREATE TABLE article_revision (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  article_id BIGINT NOT NULL,
  kind VARCHAR(8) NOT NULL,
  title VARCHAR(150) NOT NULL,
  snapshot JSON NOT NULL,
  saved_at DATETIME(3) NOT NULL,
  INDEX idx_revision_kind (kind, id),
  INDEX idx_revision_article (article_id, kind, id)
);
