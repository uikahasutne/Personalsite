package com.personalsite.blog.moment.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.QueryParams;
import com.personalsite.blog.moment.dto.MomentView;
import com.personalsite.blog.moment.service.MomentService;
import io.swagger.v3.oas.annotations.Operation;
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

import java.util.Set;

@RestController
@RequestMapping("/api/v1/admin/moments")
@Tag(name = "管理动态", description = "管理员动态分页（含未公开）、详情、创建、替换与删除（需 ADMIN Bearer 令牌）")
@SecurityRequirement(name = "bearerAuth")
public class AdminMomentController {

    private static final Set<String> LIST_PARAMS = Set.of("page", "size");

    private final MomentService momentService;

    public AdminMomentController(MomentService momentService) {
        this.momentService = momentService;
    }

    @GetMapping
    @Operation(summary = "管理端动态列表", description = "支持 page、size；含未公开，按 sortOrder 升序、createdAt 与 id 倒序")
    public PageResponse<MomentView> list(HttpServletRequest request) {
        QueryParams.rejectUnknown(request, LIST_PARAMS);
        return momentService.listAdmin(request.getParameter("page"), request.getParameter("size"));
    }

    @GetMapping("/{id}")
    @Operation(summary = "管理端动态详情", description = "不存在 404 RESOURCE_NOT_FOUND；非法 ID 400 VALIDATION_ERROR")
    public MomentView detail(@PathVariable String id, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return momentService.detailAdmin(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "创建动态", description = "接受 text、channel、images、sortOrder、published；channel 可选 timeline、screen、trips；text Markdown ≤5000，images 至多 12 个本地媒体 URL，至少一项非空；201 返回 Moment")
    public MomentView create(@RequestBody JsonNode body, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return momentService.create(body);
    }

    @PutMapping("/{id}")
    @Operation(summary = "替换动态", description = "完整替换业务字段与排序/公开状态；publishedAt 保留首次公开时间")
    public MomentView update(@PathVariable String id, @RequestBody JsonNode body, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return momentService.update(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "删除动态", description = "成功 204；不存在 404 RESOURCE_NOT_FOUND")
    public void delete(@PathVariable String id, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        momentService.delete(id);
    }
}
