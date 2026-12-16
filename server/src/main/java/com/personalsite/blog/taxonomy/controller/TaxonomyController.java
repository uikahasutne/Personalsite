package com.personalsite.blog.taxonomy.controller;

import com.personalsite.blog.taxonomy.dto.CountedTerm;
import com.personalsite.blog.taxonomy.service.TaxonomyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "分类与标签", description = "公开分类与标签列表（仅统计已发布文章，排除零篇）")
public class TaxonomyController {

    private final TaxonomyService taxonomyService;

    public TaxonomyController(TaxonomyService taxonomyService) {
        this.taxonomyService = taxonomyService;
    }

    @GetMapping("/categories")
    @Operation(summary = "分类列表", description = "返回带已发布文章数量的分类，排除零篇，按名称升序")
    public List<CountedTerm> categories() {
        return taxonomyService.listCategories();
    }

    @GetMapping("/tags")
    @Operation(summary = "标签列表", description = "返回带已发布文章数量的标签，排除零篇，按名称升序")
    public List<CountedTerm> tags() {
        return taxonomyService.listTags();
    }
}
