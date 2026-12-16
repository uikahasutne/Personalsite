package com.personalsite.blog.album.service;

import com.personalsite.blog.media.service.MediaReferenceChecker;
import com.personalsite.blog.media.service.MediaUrls;
import org.springframework.stereotype.Component;

/**
 * Protects media referenced by the feature modules (T08B): moment images, music covers,
 * game/album/project covers, album photo images, the profile avatar and local media URLs
 * embedded in the Markdown profile intro. Runs inside the media delete transaction after the
 * media row was locked, so concurrent feature writes that add references are serialized by that
 * row lock. Scalar columns and JSON arrays are matched exactly; the profile intro is parsed with
 * the same {@link MediaUrls#extractKeys(CharSequence...)} parser the writer uses, so embedded
 * references are neither missed nor falsely matched.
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
        if (mapper.countReferences(url) > 0) {
            return true;
        }
        String intro = mapper.selectProfileIntro();
        return intro != null && !intro.isEmpty()
                && MediaUrls.extractKeys(intro).contains(storageKey);
    }
}
