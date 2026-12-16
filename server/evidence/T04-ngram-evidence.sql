-- T04 ngram evidence probe (run against 127.0.0.1:13316/blog_test only).
-- Uses only the T04-owned article table and removes its own t04-evidence-% rows at start and end.
SET NAMES utf8mb4;
DELETE FROM article WHERE slug LIKE 't04-evidence-%';

INSERT INTO article (slug, title, excerpt, markdown, status, category_id, published_at, view_count, created_at, updated_at) VALUES
('t04-evidence-a', '中文搜索示例', '摘要包含示例', '正文含关键词与所有权。符号 C++、100%、a_b。英文 rust programming the quick brown fox。stopword at word。', 'PUBLISHED', NULL, '2099-01-15 01:00:00.000', 0, '2099-01-15 01:00:00.000', '2099-01-15 01:00:00.000'),
('t04-evidence-b', 'Rust Programming', 'systems language', 'Ownership and borrowing 所有权与借用。中文文章另一篇。单字测试：龙。', 'PUBLISHED', NULL, '2099-02-15 01:00:00.000', 0, '2099-02-15 01:00:00.000', '2099-02-15 01:00:00.000'),
('t04-evidence-c', 'Draft Hidden', '草稿摘要', '中文搜索草稿内容 不应出现', 'DRAFT', NULL, NULL, 0, '2099-03-15 01:00:00.000', '2099-03-15 01:00:00.000'),
('t04-evidence-d', '1000 axb', '普通摘要', '1000 and axb literal', 'PUBLISHED', NULL, '2099-01-20 01:00:00.000', 0, '2099-01-20 01:00:00.000', '2099-01-20 01:00:00.000'),
('t04-evidence-e', '跨月边界', '普通摘要', '归档月边界 16:30 UTC', 'PUBLISHED', NULL, '2099-01-31 16:30:00.000', 0, '2099-01-31 16:30:00.000', '2099-01-31 16:30:00.000'),
('t04-evidence-overlap-target', '部分重叠目标', '普通摘要', '开头 麒麟甲虫7391 结尾', 'PUBLISHED', NULL, '2098-01-05 00:00:00.000', 0, '2098-01-05 00:00:00.000', '2098-01-05 00:00:00.000'),
('t04-evidence-overlap-prefix', '仅前缀', '普通摘要', '只有 麒麟 与 甲虫 分开出现', 'PUBLISHED', NULL, '2098-01-05 00:00:01.000', 0, '2098-01-05 00:00:01.000', '2098-01-05 00:00:01.000'),
('t04-evidence-overlap-middle', '仅中段', '普通摘要', '只有 甲虫 单独出现', 'PUBLISHED', NULL, '2098-01-05 00:00:02.000', 0, '2098-01-05 00:00:02.000', '2098-01-05 00:00:02.000'),
('t04-evidence-overlap-suffix', '仅后缀', '普通摘要', '只有 7391 单独出现', 'PUBLISHED', NULL, '2098-01-05 00:00:03.000', 0, '2098-01-05 00:00:03.000', '2098-01-05 00:00:03.000'),
('t04-evidence-overlap-ends', '两端重叠', '普通摘要', '麒麟与7391不连续出现', 'PUBLISHED', NULL, '2098-01-05 00:00:04.000', 0, '2098-01-05 00:00:04.000', '2098-01-05 00:00:04.000');

SELECT '01_settings' AS section, @@version AS mysql_version, @@ngram_token_size AS ngram_token_size, @@innodb_ft_enable_stopword AS stopword_enabled;
SELECT '02_stopwords' AS section, GROUP_CONCAT(value ORDER BY value SEPARATOR ',') AS default_stopwords FROM information_schema.INNODB_FT_DEFAULT_STOPWORD;

SELECT '03_ngram_single_char_long' AS section, COUNT(*) AS rows_matched FROM article WHERE status = 'PUBLISHED' AND MATCH(title, excerpt, markdown) AGAINST ('龙' IN NATURAL LANGUAGE MODE);
SELECT '04_ngram_single_char_zhong' AS section, COUNT(*) AS rows_matched FROM article WHERE status = 'PUBLISHED' AND MATCH(title, excerpt, markdown) AGAINST ('中' IN NATURAL LANGUAGE MODE);
SELECT '05_literal_single_char_long' AS section, GROUP_CONCAT(slug ORDER BY slug) AS slugs FROM article WHERE status = 'PUBLISHED' AND (title LIKE CONCAT('%', '龙', '%') ESCAPE '!' OR excerpt LIKE CONCAT('%', '龙', '%') ESCAPE '!' OR markdown LIKE CONCAT('%', '龙', '%') ESCAPE '!');

SELECT '06_ngram_two_char_zhongwen_published_only' AS section, GROUP_CONCAT(slug ORDER BY slug) AS slugs FROM article WHERE status = 'PUBLISHED' AND MATCH(title, excerpt, markdown) AGAINST ('中文' IN NATURAL LANGUAGE MODE);
SELECT '07_ngram_body_ownership' AS section, GROUP_CONCAT(slug ORDER BY slug) AS slugs FROM article WHERE status = 'PUBLISHED' AND MATCH(title, excerpt, markdown) AGAINST ('所有权' IN NATURAL LANGUAGE MODE);

SELECT '08_ngram_stopword_at' AS section, COUNT(*) AS rows_matched FROM article WHERE status = 'PUBLISHED' AND MATCH(title, excerpt, markdown) AGAINST ('at' IN NATURAL LANGUAGE MODE);
SELECT '09_literal_stopword_at' AS section, GROUP_CONCAT(slug ORDER BY slug) AS slugs FROM article WHERE status = 'PUBLISHED' AND (title LIKE CONCAT('%', 'at', '%') ESCAPE '!' OR excerpt LIKE CONCAT('%', 'at', '%') ESCAPE '!' OR markdown LIKE CONCAT('%', 'at', '%') ESCAPE '!');

SELECT '10_ngram_symbol_cpp' AS section, COUNT(*) AS rows_matched FROM article WHERE status = 'PUBLISHED' AND MATCH(title, excerpt, markdown) AGAINST ('C++' IN NATURAL LANGUAGE MODE);
SELECT '11_literal_symbol_cpp' AS section, GROUP_CONCAT(slug ORDER BY slug) AS slugs FROM article WHERE status = 'PUBLISHED' AND (title LIKE CONCAT('%', 'C++', '%') ESCAPE '!' OR excerpt LIKE CONCAT('%', 'C++', '%') ESCAPE '!' OR markdown LIKE CONCAT('%', 'C++', '%') ESCAPE '!');

SELECT '12_ngram_percent_100' AS section, GROUP_CONCAT(slug ORDER BY slug) AS slugs FROM article WHERE status = 'PUBLISHED' AND MATCH(title, excerpt, markdown) AGAINST ('100%' IN NATURAL LANGUAGE MODE);
SELECT '13_literal_escaped_100_percent' AS section, GROUP_CONCAT(slug ORDER BY slug) AS slugs FROM article WHERE status = 'PUBLISHED' AND (title LIKE CONCAT('%', '100!%', '%') ESCAPE '!' OR excerpt LIKE CONCAT('%', '100!%', '%') ESCAPE '!' OR markdown LIKE CONCAT('%', '100!%', '%') ESCAPE '!');
SELECT '14_literal_escaped_percent_alone' AS section, GROUP_CONCAT(slug ORDER BY slug) AS slugs FROM article WHERE status = 'PUBLISHED' AND (title LIKE CONCAT('%', '!%', '%') ESCAPE '!' OR excerpt LIKE CONCAT('%', '!%', '%') ESCAPE '!' OR markdown LIKE CONCAT('%', '!%', '%') ESCAPE '!');
SELECT '15_literal_escaped_underscore_alone' AS section, GROUP_CONCAT(slug ORDER BY slug) AS slugs FROM article WHERE status = 'PUBLISHED' AND (title LIKE CONCAT('%', '!_', '%') ESCAPE '!' OR excerpt LIKE CONCAT('%', '!_', '%') ESCAPE '!' OR markdown LIKE CONCAT('%', '!_', '%') ESCAPE '!');
SELECT '16_literal_escaped_a_b' AS section, GROUP_CONCAT(slug ORDER BY slug) AS slugs FROM article WHERE status = 'PUBLISHED' AND (title LIKE CONCAT('%', 'a!_b', '%') ESCAPE '!' OR excerpt LIKE CONCAT('%', 'a!_b', '%') ESCAPE '!' OR markdown LIKE CONCAT('%', 'a!_b', '%') ESCAPE '!');

SELECT '17_draft_visible_without_status_filter' AS section, GROUP_CONCAT(slug ORDER BY slug) AS slugs FROM article WHERE MATCH(title, excerpt, markdown) AGAINST ('草稿' IN NATURAL LANGUAGE MODE);
SELECT '18_draft_hidden_with_published_filter' AS section, COUNT(*) AS rows_matched FROM article WHERE status = 'PUBLISHED' AND MATCH(title, excerpt, markdown) AGAINST ('草稿' IN NATURAL LANGUAGE MODE);

SELECT '19_archive_shanghai_month' AS section, DATE_FORMAT(DATE_ADD(published_at, INTERVAL 8 HOUR), '%Y-%m') AS shanghai_month, GROUP_CONCAT(slug ORDER BY slug) AS slugs FROM article WHERE status = 'PUBLISHED' AND slug LIKE 't04-evidence-%' GROUP BY shanghai_month ORDER BY shanghai_month;
SELECT '20_explain_match_only' AS section;
EXPLAIN SELECT slug FROM article WHERE status = 'PUBLISHED' AND MATCH(title, excerpt, markdown) AGAINST ('中文搜索' IN NATURAL LANGUAGE MODE) ORDER BY published_at DESC, id DESC LIMIT 20;
SELECT '21_explain_new_match_and_literal' AS section;
EXPLAIN SELECT slug FROM article WHERE status = 'PUBLISHED' AND MATCH(title, excerpt, markdown) AGAINST ('中文搜索' IN NATURAL LANGUAGE MODE) AND (title LIKE CONCAT('%', '中文搜索', '%') ESCAPE '!' OR excerpt LIKE CONCAT('%', '中文搜索', '%') ESCAPE '!' OR markdown LIKE CONCAT('%', '中文搜索', '%') ESCAPE '!') ORDER BY published_at DESC, id DESC LIMIT 20;

SELECT '22_partial_overlap_ngram_any_bigram' AS section, GROUP_CONCAT(slug ORDER BY slug) AS slugs FROM article WHERE status = 'PUBLISHED' AND MATCH(title, excerpt, markdown) AGAINST ('麒麟甲虫7391' IN NATURAL LANGUAGE MODE);
SELECT '23_partial_overlap_new_match_and_literal' AS section, GROUP_CONCAT(slug ORDER BY slug) AS slugs FROM article WHERE status = 'PUBLISHED' AND MATCH(title, excerpt, markdown) AGAINST ('麒麟甲虫7391' IN NATURAL LANGUAGE MODE) AND (title LIKE CONCAT('%', '麒麟甲虫7391', '%') ESCAPE '!' OR excerpt LIKE CONCAT('%', '麒麟甲虫7391', '%') ESCAPE '!' OR markdown LIKE CONCAT('%', '麒麟甲虫7391', '%') ESCAPE '!');
SELECT '24_before_cleanup' AS section, COUNT(*) AS probe_rows FROM article WHERE slug LIKE 't04-evidence-%';
DELETE FROM article WHERE slug LIKE 't04-evidence-%';
SELECT '25_after_cleanup' AS section, COUNT(*) AS probe_rows FROM article WHERE slug LIKE 't04-evidence-%';
