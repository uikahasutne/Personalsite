package com.personalsite.blog.taxonomy.mapper;

/**
 * Projection row joining article_tag with tag for batch loading article tags.
 */
public class TagAssignmentRow {

    private Long articleId;
    private Long tagId;
    private String tagName;

    public Long getArticleId() {
        return articleId;
    }

    public void setArticleId(Long articleId) {
        this.articleId = articleId;
    }

    public Long getTagId() {
        return tagId;
    }

    public void setTagId(Long tagId) {
        this.tagId = tagId;
    }

    public String getTagName() {
        return tagName;
    }

    public void setTagName(String tagName) {
        this.tagName = tagName;
    }
}
