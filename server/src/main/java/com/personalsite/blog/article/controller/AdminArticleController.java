package com.personalsite.blog.article.controller;

import com.personalsite.blog.article.dto.AdminArticleDetail;
import com.personalsite.blog.article.dto.AdminArticleSummary;
import com.personalsite.blog.article.dto.ArticleEditRequest;
import com.personalsite.blog.article.service.AdminArticleService;
import com.personalsite.blog.common.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/articles")
@Tag(name = "管理文章", description = "管理员文章草稿、发布与撤回（需 ADMIN Bearer 令牌）")
@SecurityRequirement(name = "bearerAuth")
public class AdminArticleController {

    private final AdminArticleService adminArticleService;

    public AdminArticleController(AdminArticleService adminArticleService) {
        this.adminArticleService = adminArticleService;
    }

    @GetMapping
    @Operation(summary = "管理端文章列表", description = "支持 page、size、q、status，按 updatedAt 与 id 倒序返回 Summary 加 status")
    public PageResponse<AdminArticleSummary> list(
            @Parameter(description = "页码，从 1 开始，默认 1")
            @RequestParam(required = false) String page,
            @Parameter(description = "每页数量，默认 20，最大 100")
            @RequestParam(required = false) String size,
            @Parameter(description = "关键词，去首尾空白后最多 100 字符，覆盖标题、摘要和正文")
            @RequestParam(required = false) String q,
            @Parameter(description = "状态筛选：DRAFT 或 PUBLISHED")
            @RequestParam(required = false) String status, @RequestParam(required = false) String contentType) {
        return adminArticleService.list(page, size, q, status, contentType);
    }

    @GetMapping("/{id}")
    @Operation(summary = "管理端文章详情", description = "按十进制字符串 ID 返回 AdminDetail（含 markdown 与 status）")
    public AdminArticleDetail detail(@PathVariable String id) {
        return adminArticleService.detail(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "创建文章", description = "201 返回 AdminDetail；分类标签按名称查找或创建，与文章同事务写入")
    public AdminArticleDetail create(@RequestBody ArticleEditRequest request) {
        return adminArticleService.create(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "完整替换文章", description = "200 返回 AdminDetail；草稿、发布、撤回共用；已发布编辑保持发布时间，撤回清空，再发布重新计时")
    public AdminArticleDetail update(@PathVariable String id, @RequestBody ArticleEditRequest request) {
        return adminArticleService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "删除草稿文章", description = "仅允许草稿，成功 204 无响应体；已发布 409 ARTICLE_PUBLISHED；缺失 404 ARTICLE_NOT_FOUND；不级联清理媒体与分类标签")
    public void delete(@PathVariable String id) {
        adminArticleService.delete(id);
    }
}
