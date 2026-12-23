ALTER TABLE article
    DROP CHECK chk_article_status,
    DROP CHECK chk_article_published_at,
    ADD CONSTRAINT chk_article_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'PRIVATE')),
    ADD CONSTRAINT chk_article_published_at CHECK (
        (status = 'PUBLISHED' AND published_at IS NOT NULL)
        OR (status IN ('DRAFT', 'PRIVATE') AND published_at IS NULL)
    );
