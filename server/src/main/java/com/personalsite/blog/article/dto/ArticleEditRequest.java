package com.personalsite.blog.article.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "文章编辑输入（创建与完整替换共用）")
public record ArticleEditRequest(
        @Schema(description = "标题，必填，最多 150 字符") String title,
        @Schema(description = "slug，必填，最多 120 字符，匹配 ^[a-z0-9]+(-[a-z0-9]+)*$") String slug,
        @Schema(description = "原始 Markdown，最多 500000 字符，发布时非空") String markdown,
        @Schema(description = "纯文本摘要，最多 300 字符；为空时自动生成") String excerpt,
        @Schema(description = "分类名称，可为空；按名称查找或创建") String categoryName,
        @Schema(description = "标签名称数组，去空白去重后至多 12 个，每个 1-40 字符") List<String> tagNames,
        @Schema(description = "状态：DRAFT、PUBLISHED 或 PRIVATE") String status,
        @Schema(description = "发布分区 ARTICLE 或 NOTE") String contentType,
        @Schema(description = "媒体库封面地址，空串清除，省略保留") String coverUrl
) {
    public ArticleEditRequest(String title, String slug, String markdown, String excerpt, String categoryName,
                              List<String> tagNames, String status) {
        this(title, slug, markdown, excerpt, categoryName, tagNames, status, null, null);
    }
}
