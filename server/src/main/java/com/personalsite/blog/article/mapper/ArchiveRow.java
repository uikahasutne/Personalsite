package com.personalsite.blog.article.mapper;

/**
 * Projection row for archive month counts (Asia/Shanghai month).
 */
public class ArchiveRow {

    private String archiveMonth;
    private long articleCount;

    public String getArchiveMonth() {
        return archiveMonth;
    }

    public void setArchiveMonth(String archiveMonth) {
        this.archiveMonth = archiveMonth;
    }

    public long getArticleCount() {
        return articleCount;
    }

    public void setArticleCount(long articleCount) {
        this.articleCount = articleCount;
    }
}
