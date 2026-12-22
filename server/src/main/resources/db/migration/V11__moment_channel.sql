ALTER TABLE moment ADD COLUMN channel VARCHAR(12) NOT NULL DEFAULT 'timeline',
    ADD CONSTRAINT chk_moment_channel CHECK (channel IN ('timeline','screen','trips')),
    ADD KEY idx_moment_channel_published (channel,published,published_at,id);
