package com.personalsite.blog.article.domain;

public enum ArticleStatus {
    DRAFT,
    PUBLISHED;

    /**
     * Parses the wire value strictly (only DRAFT or PUBLISHED); returns null for anything else.
     */
    public static ArticleStatus fromWire(String value) {
        if ("DRAFT".equals(value)) {
            return DRAFT;
        }
        if ("PUBLISHED".equals(value)) {
            return PUBLISHED;
        }
        return null;
    }
}
