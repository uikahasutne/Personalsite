package com.personalsite.blog.article.domain;

import com.personalsite.blog.common.error.ApiException;

public enum ContentType {
    ARTICLE, NOTE;

    public static String validate(String value) {
        if (value == null) return null;
        if (!ARTICLE.name().equals(value) && !NOTE.name().equals(value)) throw ApiException.validation();
        return value;
    }
}
