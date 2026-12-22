package com.personalsite.blog.taxonomy.service;

import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.article.domain.ContentType;
import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.RequestParams;
import com.personalsite.blog.taxonomy.domain.Category;
import com.personalsite.blog.media.service.MediaReferenceGuard;
import com.personalsite.blog.media.service.MediaUrls;
import com.personalsite.blog.taxonomy.domain.Tag;
import com.personalsite.blog.taxonomy.dto.CountedTerm;
import com.personalsite.blog.taxonomy.dto.Term;
import com.personalsite.blog.taxonomy.mapper.CategoryMapper;
import com.personalsite.blog.taxonomy.mapper.CountedTermRow;
import com.personalsite.blog.taxonomy.mapper.TagAssignmentRow;
import com.personalsite.blog.taxonomy.mapper.TagMapper;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class TaxonomyService {

    private final CategoryMapper categoryMapper;
    private final TagMapper tagMapper;

    private final MediaReferenceGuard mediaGuard;

    public TaxonomyService(CategoryMapper categoryMapper, TagMapper tagMapper, MediaReferenceGuard mediaGuard) {
        this.mediaGuard = mediaGuard;
        this.categoryMapper = categoryMapper;
        this.tagMapper = tagMapper;
    }

    @Transactional(readOnly = true)
    public List<CountedTerm> listCategories() {
        return toCountedTerms(categoryMapper.selectCountedPublished());
    }

    @Transactional(readOnly = true)
    public List<CountedTerm> listTags() {
        return toCountedTerms(tagMapper.selectCountedPublished());
    }

    // ---- Admin management (T07C): paged lists include zero-reference terms and drafts ----

    @Transactional(readOnly = true)
    public PageResponse<CountedTerm> adminListCategories(String pageRaw, String sizeRaw, String qRaw, String section) {
        String type = section == null ? "ARTICLE" : ContentType.validate(section);
        int page = RequestParams.page(pageRaw);
        int size = RequestParams.size(sizeRaw);
        String qLike = TermInputValidator.buildQueryLike(qRaw);
        long total = categoryMapper.countAdminPage(type, qLike);
        List<CountedTermRow> rows = total == 0
                ? List.of()
                : categoryMapper.selectAdminPage(type, qLike, size, (long) (page - 1) * size);
        return new PageResponse<>(toCountedTerms(rows), page, size, total);
    }

    @Transactional(readOnly = true)
    public PageResponse<CountedTerm> adminListTags(String pageRaw, String sizeRaw, String qRaw) {
        int page = RequestParams.page(pageRaw);
        int size = RequestParams.size(sizeRaw);
        String qLike = TermInputValidator.buildQueryLike(qRaw);
        long total = tagMapper.countAdminPage(qLike);
        List<CountedTermRow> rows = total == 0
                ? List.of()
                : tagMapper.selectAdminPage(qLike, size, (long) (page - 1) * size);
        return new PageResponse<>(toCountedTerms(rows), page, size, total);
    }

    @Transactional
    public CountedTerm adminCreateCategory(String name, String section) {
        LocalDateTime now = nowUtc();
        Category category = new Category();
        category.setName(name);
        category.setContentType(section == null ? "ARTICLE" : ContentType.validate(section));
        category.setCreatedAt(now);
        category.setUpdatedAt(now);
        try {
            categoryMapper.insertCategory(category);
        } catch (DuplicateKeyException ex) {
            throw ApiException.termConflict();
        }
        if (category.getId() == null) {
            throw new IllegalStateException("Category insert returned no id");
        }
        return new CountedTerm(String.valueOf(category.getId()), name, 0L);
    }

    @Transactional
    public CountedTerm adminCreateTag(String name) {
        LocalDateTime now = nowUtc();
        Tag tag = new Tag();
        tag.setName(name);
        tag.setCreatedAt(now);
        tag.setUpdatedAt(now);
        try {
            tagMapper.insertTag(tag);
        } catch (DuplicateKeyException ex) {
            throw ApiException.termConflict();
        }
        if (tag.getId() == null) {
            throw new IllegalStateException("Tag insert returned no id");
        }
        return new CountedTerm(String.valueOf(tag.getId()), name, 0L);
    }

    @Transactional
    public CountedTerm adminSetCover(String idRaw, String url) {
        Long id = RequestParams.requiredId(idRaw);
        if (url == null || (!url.isEmpty() && MediaUrls.keyFromExactUrl(url) == null)) {
            throw ApiException.validation();
        }
        mediaGuard.lockAndRequireExisting(MediaUrls.extractKeys(url));
        Category existing = categoryMapper.findByIdForUpdate(id);
        if (existing == null) throw ApiException.termNotFound();
        categoryMapper.updateCover(id, url, nowUtc());
        return new CountedTerm(idRaw, existing.getName(), categoryMapper.countArticleReferences(id), url);
    }

    /**
     * Renames a category in place; article.category_id and article_tag relations are unchanged
     * because relations are keyed by id. A name already used by another row maps to
     * 409 TERM_CONFLICT via the unique key.
     */
    @Transactional
    public CountedTerm adminRenameCategory(String idRaw, String name) {
        Long id = RequestParams.requiredId(idRaw);
        Category existing = categoryMapper.findByIdForUpdate(id);
        if (existing == null) {
            throw ApiException.termNotFound();
        }
        LocalDateTime now = nowUtc();
        try {
            int updated = categoryMapper.updateName(id, name, now);
            if (updated != 1) {
                throw ApiException.termNotFound();
            }
        } catch (DuplicateKeyException ex) {
            throw ApiException.termConflict();
        }
        return new CountedTerm(String.valueOf(id), name, categoryMapper.countArticleReferences(id), existing.getCoverUrl());
    }

    @Transactional
    public CountedTerm adminRenameTag(String idRaw, String name) {
        Long id = RequestParams.requiredId(idRaw);
        Tag existing = tagMapper.findByIdForUpdate(id);
        if (existing == null) {
            throw ApiException.termNotFound();
        }
        LocalDateTime now = nowUtc();
        try {
            int updated = tagMapper.updateName(id, name, now);
            if (updated != 1) {
                throw ApiException.termNotFound();
            }
        } catch (DuplicateKeyException ex) {
            throw ApiException.termConflict();
        }
        return new CountedTerm(String.valueOf(id), name, tagMapper.countArticleReferences(id));
    }

    /**
     * Deletes an unreferenced category. The row is locked first so a concurrent article write
     * that resolves the category by name (FOR SHARE / upsert) is serialized; the reference check
     * uses a current locking read, and the foreign key constraint is a final backstop that maps
     * to 409 TERM_IN_USE. Deletion never cascades to media or articles.
     */
    @Transactional
    public void adminDeleteCategory(String idRaw) {
        Long id = RequestParams.requiredId(idRaw);
        Category existing = categoryMapper.findByIdForUpdate(id);
        if (existing == null) {
            throw ApiException.termNotFound();
        }
        try {
            categoryMapper.deleteCategoryById(id);
        } catch (DataAccessException ex) {
            // article.category_id is ON DELETE RESTRICT: a concurrent article write that
            // referenced the category before the delete committed makes the FK check fail
            // (the failed statement is rolled back; the transaction ends with 409 TERM_IN_USE).
            throw ApiException.termInUse();
        }
    }

    @Transactional
    public void adminDeleteTag(String idRaw) {
        Long id = RequestParams.requiredId(idRaw);
        Tag existing = tagMapper.findByIdForUpdate(id);
        if (existing == null) {
            throw ApiException.termNotFound();
        }
        try {
            tagMapper.deleteTagById(id);
        } catch (DataAccessException ex) {
            // FK backstop for article_tag.tag_id ON DELETE RESTRICT.
            throw ApiException.termInUse();
        }
    }

    /**
     * Batch-loads tags for a list of articles preserving the mapper's name/id ordering.
     */
    @Transactional(readOnly = true)
    public Map<Long, List<Term>> findTagsByArticleIds(Collection<Long> articleIds) {
        Map<Long, List<Term>> grouped = new LinkedHashMap<>();
        if (articleIds == null || articleIds.isEmpty()) {
            return grouped;
        }
        List<TagAssignmentRow> rows = tagMapper.selectTagRowsByArticleIds(articleIds);
        for (TagAssignmentRow row : rows) {
            grouped.computeIfAbsent(row.getArticleId(), key -> new ArrayList<>())
                    .add(new Term(String.valueOf(row.getTagId()), row.getTagName()));
        }
        return grouped;
    }

    /**
     * Finds or creates a category by name inside the article write transaction.
     *
     * Concurrency protocol (T07C "条件写入和外键冲突处理保证并发一致"):
     * - The initial lookup is a plain consistent read; it never locks a missing unique-key gap
     *   (a gap lock held before an insert deadlocks against concurrent admin create/delete).
     * - A row seen by the snapshot is then locked with a shared primary-key lock (FOR SHARE, no
     *   gap lock) that lasts until the article commits. If the admin delete already committed,
     *   that lock misses: the snapshot still shows the row, so instead of re-reading we fall
     *   through to an insert, which is a current read and creates a fresh row for the name. If
     *   the shared lock is won, the concurrent DELETE waits for this transaction and then fails
     *   its foreign-key/restrict check -> 409 TERM_IN_USE.
     * - A concurrent admin create/rename wins the unique key: our plain INSERT reports a
     *   duplicate; a locking read by unique name (row now exists, no gap lock) returns and locks
     *   the winning row. Deleting it again in between simply repeats the loop.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Long resolveCategoryId(String name, String contentType, LocalDateTime now) {
        if (name == null) {
            return null;
        }
        Category existing = categoryMapper.findByName(name, contentType);
        if (existing != null && categoryMapper.lockExistingForShare(existing.getId()) != null) {
            return existing.getId();
        }
        for (int attempt = 0; attempt < 6; attempt++) {
            Category created = new Category();
            created.setContentType(contentType);
            created.setName(name);
            created.setCreatedAt(now);
            created.setUpdatedAt(now);
            try {
                categoryMapper.insertCategory(created);
                if (created.getId() == null) {
                    throw new IllegalStateException("Category insert returned no id");
                }
                return created.getId();
            } catch (DuplicateKeyException ex) {
                Category winner = categoryMapper.findByNameForUpdate(name, contentType);
                if (winner != null) {
                    return winner.getId();
                }
            }
        }
        throw new IllegalStateException("Category could not be resolved under concurrent writes");
    }

    /**
     * Finds or creates tags by name and returns distinct tag ids preserving input order.
     * Must run inside the article write transaction and follows the same protocol as
     * {@link #resolveCategoryId}. Returned ids are sorted ascending so multi-row locks are
     * acquired in one total order.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Long> resolveTagIds(List<String> names, LocalDateTime now) {
        if (names == null || names.isEmpty()) {
            return List.of();
        }
        List<String> distinct = new ArrayList<>(new LinkedHashSet<>(names));
        Map<String, Long> resolved = new LinkedHashMap<>();
        for (String name : distinct) {
            resolved.put(name, resolveTagId(name, now));
        }
        List<Long> ids = new ArrayList<>(new LinkedHashSet<>(resolved.values()));
        ids.sort(Long::compareTo);
        return List.copyOf(ids);
    }

    private Long resolveTagId(String name, LocalDateTime now) {
        Tag existing = tagMapper.findByName(name);
        if (existing != null && tagMapper.lockExistingForShare(existing.getId()) != null) {
            return existing.getId();
        }
        for (int attempt = 0; attempt < 6; attempt++) {
            Tag created = new Tag();
            created.setName(name);
            created.setCreatedAt(now);
            created.setUpdatedAt(now);
            try {
                tagMapper.insertTag(created);
                if (created.getId() == null) {
                    throw new IllegalStateException("Tag insert returned no id");
                }
                return created.getId();
            } catch (DuplicateKeyException ex) {
                Tag winner = tagMapper.findByNameForUpdate(name);
                if (winner != null) {
                    return winner.getId();
                }
            }
        }
        throw new IllegalStateException("Tag could not be resolved under concurrent writes");
    }

    private static List<CountedTerm> toCountedTerms(List<CountedTermRow> rows) {
        return rows.stream()
                .map(row -> new CountedTerm(String.valueOf(row.getId()), row.getName(), row.getArticleCount(), row.getCoverUrl()))
                .toList();
    }

    private static LocalDateTime nowUtc() {
        return LocalDateTime.now(Clock.systemUTC()).truncatedTo(ChronoUnit.MILLIS);
    }
}
