package com.personalsite.blog.taxonomy.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.QueryParams;
import com.personalsite.blog.common.web.RequestParams;
import com.personalsite.blog.taxonomy.dto.CountedTerm;
import com.personalsite.blog.taxonomy.service.TaxonomyService;
import com.personalsite.blog.taxonomy.service.TermInputValidator;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "管理分类与标签", description = "管理员分类、标签分页、创建、改名与删除（需 ADMIN Bearer 令牌）；计数含草稿与零引用项")
@SecurityRequirement(name = "bearerAuth")
public class AdminTaxonomyController {

    private static final java.util.Set<String> LIST_PARAMS = java.util.Set.of("page", "size", "q");

    private final TaxonomyService taxonomyService;

    public AdminTaxonomyController(TaxonomyService taxonomyService) {
        this.taxonomyService = taxonomyService;
    }

    @GetMapping("/categories")
    @Operation(summary = "管理端分类列表", description = "支持 page、size、q（按名称包含筛选）；分页含零引用项，articleCount 计入草稿与已发布；按名称与 id 升序")
    public PageResponse<CountedTerm> listCategories(
            @Parameter(description = "页码，从 1 开始，默认 1") HttpServletRequest request) {
        QueryParams.rejectUnknown(request, java.util.Set.of("page","size","q","contentType"));
        return taxonomyService.adminListCategories(
                request.getParameter("page"), request.getParameter("size"), request.getParameter("q"), request.getParameter("contentType"));
    }

    @GetMapping("/tags")
    @Operation(summary = "管理端标签列表", description = "支持 page、size、q（按名称包含筛选）；分页含零引用项，articleCount 计入草稿与已发布；按名称与 id 升序")
    public PageResponse<CountedTerm> listTags(HttpServletRequest request) {
        QueryParams.rejectUnknown(request, LIST_PARAMS);
        return taxonomyService.adminListTags(
                request.getParameter("page"), request.getParameter("size"), request.getParameter("q"));
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "创建分类", description = "接受 {\"name\"}，去首尾空白后 1–40 字符；返回 201 CountedTerm；重名 409 TERM_CONFLICT")
    public CountedTerm createCategory(@RequestBody JsonNode body, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, java.util.Set.of("contentType"));
        return taxonomyService.adminCreateCategory(TermInputValidator.validateName(body), request.getParameter("contentType"));
    }

    @PostMapping("/tags")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "创建标签", description = "接受 {\"name\"}，去首尾空白后 1–40 字符；返回 201 CountedTerm；重名 409 TERM_CONFLICT")
    public CountedTerm createTag(@RequestBody JsonNode body, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, java.util.Set.of());
        return taxonomyService.adminCreateTag(TermInputValidator.validateName(body));
    }

    @PutMapping("/categories/{id}/cover")
    public CountedTerm setCategoryCover(@PathVariable String id, @RequestBody JsonNode body) {
        return taxonomyService.adminSetCover(id, body.path("coverUrl").textValue());
    }

    @PutMapping("/categories/{id}")
    @Operation(summary = "分类改名", description = "接受 {\"name\"}；保留既有文章关联并返回 200 CountedTerm；重名 409 TERM_CONFLICT；缺失 404 TERM_NOT_FOUND")
    public CountedTerm renameCategory(@PathVariable String id, @RequestBody JsonNode body,
                                      HttpServletRequest request) {
        QueryParams.rejectUnknown(request, java.util.Set.of());
        RequestParams.requiredId(id);
        return taxonomyService.adminRenameCategory(id, TermInputValidator.validateName(body));
    }

    @PutMapping("/tags/{id}")
    @Operation(summary = "标签改名", description = "接受 {\"name\"}；保留既有文章关联并返回 200 CountedTerm；重名 409 TERM_CONFLICT；缺失 404 TERM_NOT_FOUND")
    public CountedTerm renameTag(@PathVariable String id, @RequestBody JsonNode body,
                                 HttpServletRequest request) {
        QueryParams.rejectUnknown(request, java.util.Set.of());
        RequestParams.requiredId(id);
        return taxonomyService.adminRenameTag(id, TermInputValidator.validateName(body));
    }

    @DeleteMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "删除分类", description = "成功 204；被文章引用 409 TERM_IN_USE；缺失 404 TERM_NOT_FOUND；不级联清理媒体或其它词条")
    public void deleteCategory(@PathVariable String id, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, java.util.Set.of());
        taxonomyService.adminDeleteCategory(id);
    }

    @DeleteMapping("/tags/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "删除标签", description = "成功 204；被文章引用 409 TERM_IN_USE；缺失 404 TERM_NOT_FOUND；不级联清理媒体或其它词条")
    public void deleteTag(@PathVariable String id, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, java.util.Set.of());
        taxonomyService.adminDeleteTag(id);
    }
}
