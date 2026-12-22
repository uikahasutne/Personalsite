package com.personalsite.blog.moment.controller;

import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.moment.dto.MomentView;
import com.personalsite.blog.moment.service.MomentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

@RestController
@RequestMapping("/api/v1/moments")
@Tag(name = "动态", description = "公开动态时间线（仅已公开，按首次公开时间倒序）")
public class MomentController {

    private static final Set<String> LIST_PARAMS = Set.of("page", "size", "channel");

    private final MomentService momentService;

    public MomentController(MomentService momentService) {
        this.momentService = momentService;
    }

    @GetMapping
    @Operation(summary = "公开动态列表", description = "支持 page、size、channel；仅返回 published=true，按 publishedAt 与 id 倒序")
    public PageResponse<MomentView> list(HttpServletRequest request) {
        com.personalsite.blog.common.web.QueryParams.rejectUnknown(request, LIST_PARAMS);
        return momentService.listPublic(request.getParameter("page"), request.getParameter("size"), request.getParameter("channel"));
    }

    @GetMapping("/{id}")
    @Operation(summary = "公开动态详情", description = "仅已公开可见；未公开或不存在返回 404 RESOURCE_NOT_FOUND")
    public MomentView detail(@PathVariable String id, HttpServletRequest request) {
        com.personalsite.blog.common.web.QueryParams.rejectUnknown(request, Set.of());
        return momentService.detailPublic(id);
    }
}
