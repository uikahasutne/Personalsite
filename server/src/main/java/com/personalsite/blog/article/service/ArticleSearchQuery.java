package com.personalsite.blog.article.service;

import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.common.web.RequestParams;

/**
 * Validated search query.
 *
 * <p>MySQL 8 ngram (token_size=2) is used as a candidate filter for normal multi-character
 * queries, but it is always ANDed with an escaped literal contiguous match so an article that
 * only shares one overlapping bigram is never returned. When ngram cannot cover a query
 * (single characters, stopword-only 2-grams such as "at"/"is", symbols such as "C++") the
 * service falls back to literal-only matching. For queries containing the SQL wildcard
 * characters {@code %} or {@code _} the MATCH branch is disabled from the start so ngram
 * tokens cannot widen the search beyond the literal text.</p>
 */
public final class ArticleSearchQuery {

    public static final int MAX_LENGTH = 100;
    private static final ArticleSearchQuery EMPTY = new ArticleSearchQuery(false, false, null, null);

    private final boolean active;
    private final boolean useFulltext;
    private final String text;
    private final String likePattern;

    private ArticleSearchQuery(boolean active, boolean useFulltext, String text, String likePattern) {
        this.active = active;
        this.useFulltext = useFulltext;
        this.text = text;
        this.likePattern = likePattern;
    }

    public static ArticleSearchQuery of(String raw) {
        if (raw == null) {
            return EMPTY;
        }
        String trimmed = raw.strip();
        if (trimmed.isEmpty()) {
            return EMPTY;
        }
        if (RequestParams.charCount(trimmed) > MAX_LENGTH) {
            throw ApiException.validation();
        }
        String escaped = trimmed
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        boolean fulltext = RequestParams.charCount(trimmed) >= 2
                && trimmed.indexOf('%') < 0
                && trimmed.indexOf('_') < 0;
        return new ArticleSearchQuery(true, fulltext, trimmed, escaped);
    }

    public boolean isActive() {
        return active;
    }

    public boolean isUseFulltext() {
        return useFulltext;
    }

    public String getText() {
        return text;
    }

    public String getLikePattern() {
        return likePattern;
    }
}
