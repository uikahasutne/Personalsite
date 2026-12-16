package com.personalsite.blog.media.service;

import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.media.mapper.MediaMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Serializes writers that add media references (settings saves and article writes) with
 * {@link MediaService#delete(String)} via row locks on the referenced media rows.
 *
 * Lock order contract: every multi-row writer resolves the storage keys to primary ids with a
 * plain lookup and then locks those media rows by primary key in ascending id order
 * ({@code SELECT id ... WHERE id IN (...) ORDER BY id FOR UPDATE}). Media deletion locks its
 * single target row by primary key first and only then touches secondary indexes while deleting.
 * Because no reference writer ever holds a secondary-index lock while waiting for a primary row
 * lock, all writers acquire primary locks in one total order and cannot deadlock with deletion.
 * Deletion checks references only after holding the row lock, so a concurrent delete either
 * observes the committed reference (409 MEDIA_IN_USE) or wins first and the reference writer
 * observes the missing row through its locking read and rejects the write (400 VALIDATION_ERROR);
 * a dangling reference can never be committed.
 */
@Component
public class MediaReferenceGuard {

    private final MediaMapper mediaMapper;

    public MediaReferenceGuard(MediaMapper mediaMapper) {
        this.mediaMapper = mediaMapper;
    }

    /**
     * Locks every referenced media row in ascending primary id order and requires all of them
     * to still exist. Missing keys reject the write with 400 VALIDATION_ERROR.
     */
    public void lockAndRequireExisting(Collection<String> storageKeys) {
        if (storageKeys == null || storageKeys.isEmpty()) {
            return;
        }
        List<String> sortedKeys = new ArrayList<>(new TreeSet<>(storageKeys));
        List<Long> foundIds = mediaMapper.selectIdsByStorageKeys(sortedKeys);
        Set<Long> uniqueIds = new HashSet<>(foundIds == null ? List.of() : foundIds);
        if (uniqueIds.size() != sortedKeys.size()) {
            throw ApiException.validation();
        }
        List<Long> sortedIds = new ArrayList<>(new TreeSet<>(uniqueIds));
        List<Long> lockedIds = mediaMapper.selectIdsByIdsForUpdate(sortedIds);
        Set<Long> lockedSet = new HashSet<>(lockedIds == null ? List.of() : lockedIds);
        if (lockedSet.size() != sortedIds.size() || !lockedSet.containsAll(sortedIds)) {
            throw ApiException.validation();
        }
    }
}
