package com.personalsite.blog.media.service;

/**
 * Extension point used before deleting a media object. T07M registers the article reference
 * checker (draft and published articles); T07S will register a settings reference checker.
 */
public interface MediaReferenceChecker {

    /**
     * @param storageKey random 32-character storage key
     * @param url        fixed public URL {@code /api/v1/media/{key}} stored in content/settings
     * @return true when any draft, published content or settings still reference this media
     */
    boolean isReferenced(String storageKey, String url);
}
