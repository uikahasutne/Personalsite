ALTER TABLE profile ADD COLUMN photo VARCHAR(64) NOT NULL DEFAULT '';
ALTER TABLE media ADD COLUMN folder VARCHAR(16) NOT NULL DEFAULT 'OTHER',
    ADD INDEX idx_media_folder (folder,created_at,id);
UPDATE media m SET folder = CASE
 WHEN EXISTS (SELECT 1 FROM category c WHERE c.cover_url=CONCAT('/api/v1/media/',m.storage_key))
   OR EXISTS (SELECT 1 FROM article a WHERE a.cover_url=CONCAT('/api/v1/media/',m.storage_key)) THEN 'COVER'
 WHEN EXISTS (SELECT 1 FROM moment d WHERE JSON_CONTAINS(d.images,JSON_QUOTE(CONCAT('/api/v1/media/',m.storage_key))) OR INSTR(d.text,CONCAT('/api/v1/media/',m.storage_key))>0) THEN 'MOMENT'
 WHEN EXISTS (SELECT 1 FROM article a WHERE a.content_type='NOTE' AND INSTR(a.markdown,CONCAT('/api/v1/media/',m.storage_key))>0) THEN 'NOTE'
 WHEN EXISTS (SELECT 1 FROM article a WHERE a.content_type='ARTICLE' AND INSTR(a.markdown,CONCAT('/api/v1/media/',m.storage_key))>0) THEN 'ARTICLE'
 ELSE 'OTHER' END;
