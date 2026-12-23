package com.personalsite.blog.article.domain;

public enum ArticleStatus {
    DRAFT,
    PUBLISHED,
    PRIVATE;

    /**
     * Parses status names case-sensitively; returns null for invalid values.
     */
    public static ArticleStatus fromWire(String value) {
        return switch (value == null ? "" : value) {
            case "DRAFT" -> DRAFT;
            case "PUBLISHED" -> PUBLISHED;
            case "PRIVATE" -> PRIVATE;
            default -> null;
        };
    }
}
