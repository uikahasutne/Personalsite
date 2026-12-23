package com.personalsite.blog.article.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalsite.blog.article.dto.AdminArticleDetail;
import com.personalsite.blog.article.dto.ArticleEditRequest;
import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.taxonomy.dto.Term;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ArticleRevisions {
    private final JdbcTemplate db;
    private final ObjectMapper json;

    public ArticleRevisions(JdbcTemplate db, ObjectMapper json) {
        this.db = db;
        this.json = json;
    }

    public record Entry(String id, String title, String savedAt) {}

    // Save in the original write transaction. Restores always create an unpublished copy.
    void save(AdminArticleDetail old, boolean deleted) {
        ArticleEditRequest copy = new ArticleEditRequest(old.title(), old.slug(), old.markdown(), old.excerpt(),
                old.category() == null ? null : old.category().name(), old.tags().stream().map(Term::name).toList(),
                "PRIVATE", old.contentType(), old.coverUrl());
        try {
            db.update("INSERT INTO article_revision(article_id,kind,title,snapshot,saved_at) VALUES(?,?,?,?,UTC_TIMESTAMP(3))",
                    old.id(), deleted ? "DELETE" : "EDIT", old.title(), json.writeValueAsString(copy));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Cannot record article revision", ex);
        }
    }

    public List<Entry> list(boolean deleted, long before) {
        return db.query("SELECT id,title,saved_at FROM article_revision WHERE kind=? AND id<? ORDER BY id DESC LIMIT 30",
                (row, n) -> new Entry(row.getString(1), row.getString(2), row.getTimestamp(3).toLocalDateTime() + "Z"),
                deleted ? "DELETE" : "EDIT", before);
    }

    public ArticleEditRequest read(long id) {
        var rows = db.queryForList("SELECT snapshot FROM article_revision WHERE id=?", String.class, id);
        if (rows.isEmpty()) throw ApiException.articleNotFound();
        try {
            return json.readValue(rows.getFirst(), ArticleEditRequest.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Cannot read article revision", ex);
        }
    }
}
