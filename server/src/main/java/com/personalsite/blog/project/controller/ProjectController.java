package com.personalsite.blog.project.controller;

import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.QueryParams;
import com.personalsite.blog.project.dto.ProjectView;
import com.personalsite.blog.project.service.ProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

@RestController
@RequestMapping("/api/v1/projects")
@Tag(name = "项目", description = "公开项目展示（仅已公开，按 sortOrder 升序、createdAt 与 id 倒序）")
public class ProjectController {

    private static final Set<String> LIST_PARAMS = Set.of("page", "size");

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @GetMapping
    @Operation(summary = "公开项目列表", description = "支持 page、size；仅返回 published=true")
    public PageResponse<ProjectView> list(HttpServletRequest request) {
        QueryParams.rejectUnknown(request, LIST_PARAMS);
        return projectService.listPublic(request.getParameter("page"), request.getParameter("size"));
    }

    @GetMapping("/{id}")
    @Operation(summary = "公开项目详情", description = "未公开或不存在返回 404 RESOURCE_NOT_FOUND")
    public ProjectView detail(@PathVariable String id, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return projectService.detailPublic(id);
    }
}
