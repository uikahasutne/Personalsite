package com.personalsite.blog.article.controller;

import com.personalsite.blog.article.dto.ArticleDetail;
import com.personalsite.blog.article.dto.ArticleSummary;
import com.personalsite.blog.article.dto.ViewCountResponse;
import com.personalsite.blog.article.service.PublicArticleService;
import com.personalsite.blog.common.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/articles")
@Tag(name = "公开文章", description = "已发布文章列表、搜索、详情与访问计数")
public class PublicArticleController {

    private final PublicArticleService publicArticleService;

    public PublicArticleController(PublicArticleService publicArticleService) {
        this.publicArticleService = publicArticleService;
    }

    @GetMapping
    @Operation(summary = "文章列表与搜索", description = "仅返回已发布文章；非空筛选取交集；发布时间与 id 倒序")
    public PageResponse<ArticleSummary> list(
            @Parameter(description = "页码，从 1 开始，默认 1")
            @RequestParam(required = false) String page,
            @Parameter(description = "每页数量，默认 20，最大 100")
            @RequestParam(required = false) String size,
            @Parameter(description = "关键词，去首尾空白后最多 100 字符，覆盖标题、摘要和正文")
            @RequestParam(required = false) String q,
            @Parameter(description = "分类 ID（十进制字符串）")
            @RequestParam(required = false) String categoryId,
            @Parameter(description = "标签 ID（十进制字符串）")
            @RequestParam(required = false) String tagId,
            @Parameter(description = "归档月份 YYYY-MM（Asia/Shanghai）")
            @RequestParam(required = false) String month) {
        return publicArticleService.list(page, size, q, categoryId, tagId, month);
    }

    @GetMapping("/{slug}")
    @Operation(summary = "文章详情", description = "仅返回已公开发布的文章；其他情况统一返回 404 ARTICLE_NOT_FOUND；GET 不计数")
    public ArticleDetail detail(@PathVariable String slug) {
        return publicArticleService.detail(slug);
    }

    @PostMapping("/{slug}/views")
    @Operation(summary = "递增访问量", description = "原子递增已公开发布文章的访问计数并返回最新 viewCount；其他情况统一返回 404 ARTICLE_NOT_FOUND")
    public ViewCountResponse incrementViews(@PathVariable String slug) {
        return publicArticleService.incrementViews(slug);
    }
}
