ALTER TABLE category
  ADD COLUMN content_type VARCHAR(12) NOT NULL DEFAULT 'ARTICLE',
  ADD CONSTRAINT chk_category_section CHECK (content_type IN ('ARTICLE','NOTE')),
  DROP INDEX uk_category_name,
  ADD UNIQUE KEY uk_category_section_name(content_type,name);
ALTER TABLE article
  ADD COLUMN content_type VARCHAR(12) NOT NULL DEFAULT 'ARTICLE',
  ADD CONSTRAINT chk_article_section CHECK (content_type IN ('ARTICLE','NOTE')),
  ADD KEY idx_section_updated(content_type,updated_at,id);

-- Old imports used the category as a section and a tag as the notebook name.
UPDATE article a JOIN category c ON c.id=a.category_id
SET a.content_type='NOTE' WHERE c.name='笔记';

CREATE TEMPORARY TABLE legacy_notebook AS
SELECT a.id, MIN(TRIM(SUBSTRING(t.name,5))) AS name
FROM article a JOIN article_tag x ON x.article_id=a.id JOIN tag t ON t.id=x.tag_id
WHERE a.content_type='NOTE' AND t.name LIKE '笔记本:%' AND TRIM(SUBSTRING(t.name,5)) <> ''
GROUP BY a.id;
INSERT INTO category(content_type,name,created_at,updated_at)
SELECT DISTINCT 'NOTE',name,UTC_TIMESTAMP(3),UTC_TIMESTAMP(3) FROM legacy_notebook;
UPDATE article a LEFT JOIN legacy_notebook b ON a.id=b.id
LEFT JOIN category c ON c.name=b.name AND c.content_type='NOTE'
SET a.category_id=c.id WHERE a.content_type='NOTE';
DROP TEMPORARY TABLE legacy_notebook;
