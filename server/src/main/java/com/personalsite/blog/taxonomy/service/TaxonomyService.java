package com.personalsite.blog.taxonomy.service;

import com.personalsite.blog.taxonomy.domain.Category;
import com.personalsite.blog.taxonomy.domain.Tag;
import com.personalsite.blog.taxonomy.dto.CountedTerm;
import com.personalsite.blog.taxonomy.dto.Term;
import com.personalsite.blog.taxonomy.mapper.CategoryMapper;
import com.personalsite.blog.taxonomy.mapper.CountedTermRow;
import com.personalsite.blog.taxonomy.mapper.TagAssignmentRow;
import com.personalsite.blog.taxonomy.mapper.TagMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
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

    public TaxonomyService(CategoryMapper categoryMapper, TagMapper tagMapper) {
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
     * Finds or creates a category by name. Must run inside the article write transaction so a
     * later article failure rolls the new term back together with the article and relations.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Long resolveCategoryId(String name, LocalDateTime now) {
        if (name == null) {
            return null;
        }
        Category existing = categoryMapper.findByName(name);
        if (existing != null) {
            return existing.getId();
        }
        categoryMapper.upsertByName(name, now, now);
        Category created = categoryMapper.findByName(name);
        if (created == null) {
            throw new IllegalStateException("Category could not be resolved after upsert");
        }
        return created.getId();
    }

    /**
     * Finds or creates tags by name and returns distinct tag ids preserving input order.
     * Must run inside the article write transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Long> resolveTagIds(List<String> names, LocalDateTime now) {
        if (names == null || names.isEmpty()) {
            return List.of();
        }
        Set<Long> ids = new LinkedHashSet<>();
        for (String name : names) {
            Tag existing = tagMapper.findByName(name);
            if (existing != null) {
                ids.add(existing.getId());
                continue;
            }
            tagMapper.upsertByName(name, now, now);
            Tag created = tagMapper.findByName(name);
            if (created == null) {
                throw new IllegalStateException("Tag could not be resolved after upsert");
            }
            ids.add(created.getId());
        }
        return List.copyOf(ids);
    }

    private static List<CountedTerm> toCountedTerms(List<CountedTermRow> rows) {
        return rows.stream()
                .map(row -> new CountedTerm(String.valueOf(row.getId()), row.getName(), row.getArticleCount()))
                .toList();
    }
}
