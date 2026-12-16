package com.personalsite.blog.album.service;

import com.personalsite.blog.media.service.MediaReferenceChecker;
import org.springframework.stereotype.Component;

/**
 * Protects media referenced by the feature modules (T08B): moment images, music covers,
 * game/album/project covers, album photo images and the profile avatar. Runs inside the media
 * delete transaction after the media row was locked, so concurrent feature writes that add
 * references are serialized by that row lock. Local media URLs are matched exactly against the
 * stored columns / JSON arrays (JSON_CONTAINS with JSON_QUOTE), never by substring matching.
 */
@Component
public class FeatureMediaReferenceChecker implements MediaReferenceChecker {

    private final FeatureMediaReferenceMapper mapper;

    public FeatureMediaReferenceChecker(FeatureMediaReferenceMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public boolean isReferenced(String storageKey, String url) {
        if (url == null || url.isEmpty()) {
            return false;
        }
        return mapper.countReferences(url) > 0;
    }
}
