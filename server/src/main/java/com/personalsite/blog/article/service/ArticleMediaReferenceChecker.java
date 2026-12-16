package com.personalsite.blog.article.service;

import com.personalsite.blog.article.mapper.ArticleMapper;
import com.personalsite.blog.media.service.MediaReferenceChecker;
import org.springframework.stereotype.Component;

/**
 * Protects media referenced by any article, including drafts and unpublished edits.
 * The fixed public media URL is searched literally in title, excerpt and Markdown.
 */
@Component
public class ArticleMediaReferenceChecker implements MediaReferenceChecker {

    private final ArticleMapper articleMapper;

    public ArticleMediaReferenceChecker(ArticleMapper articleMapper) {
        this.articleMapper = articleMapper;
    }

    @Override
    public boolean isReferenced(String storageKey, String url) {
        if (url == null || url.isEmpty()) {
            return false;
        }
        return articleMapper.countByMediaUrl("%" + url + "%") > 0;
    }
}
