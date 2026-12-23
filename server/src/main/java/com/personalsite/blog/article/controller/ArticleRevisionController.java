package com.personalsite.blog.article.controller;

import com.personalsite.blog.article.dto.ArticleEditRequest;
import com.personalsite.blog.article.service.ArticleRevisions;
import com.personalsite.blog.common.web.RequestParams;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/article-revisions")
public class ArticleRevisionController {
    private final ArticleRevisions revisions;

    public ArticleRevisionController(ArticleRevisions revisions) {
        this.revisions = revisions;
    }

    @GetMapping
    public List<ArticleRevisions.Entry> list(@RequestParam(defaultValue = "false") boolean deleted,
                                             @RequestParam(required = false) String before) {
        return revisions.list(deleted, before == null ? Long.MAX_VALUE : RequestParams.requiredId(before));
    }

    @GetMapping("/{id}")
    public ArticleEditRequest detail(@PathVariable String id) {
        return revisions.read(RequestParams.requiredId(id));
    }
}
