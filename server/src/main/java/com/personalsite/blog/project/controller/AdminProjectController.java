package com.personalsite.blog.project.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.QueryParams;
import com.personalsite.blog.project.dto.ProjectView;
import com.personalsite.blog.project.service.ProjectService;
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
@RequestMapping("/api/v1/admin/projects")
@Tag(name = "管理项目", description = "管理员项目分页、详情、创建、替换与删除（需 ADMIN Bearer 令牌）")
@SecurityRequirement(name = "bearerAuth")
public class AdminProjectController {

    private static final Set<String> LIST_PARAMS = Set.of("page", "size");

    private final ProjectService projectService;

    public AdminProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @GetMapping
    @Operation(summary = "管理端项目列表", description = "支持 page、size；含未公开，按 sortOrder 升序、createdAt 与 id 倒序")
    public PageResponse<ProjectView> list(HttpServletRequest request) {
        QueryParams.rejectUnknown(request, LIST_PARAMS);
        return projectService.listAdmin(request.getParameter("page"), request.getParameter("size"));
    }

    @GetMapping("/{id}")
    @Operation(summary = "管理端项目详情")
    public ProjectView detail(@PathVariable String id, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return projectService.detailAdmin(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "创建项目", description = "title 必填 ≤150；description ≤5000；techStack 去重后 ≤30 项且每项 1-40；repoUrl/demoUrl 为绝对 HTTPS 或空；status 枚举")
    public ProjectView create(@RequestBody JsonNode body, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return projectService.create(body);
    }

    @PutMapping("/{id}")
    @Operation(summary = "替换项目")
    public ProjectView update(@PathVariable String id, @RequestBody JsonNode body, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return projectService.update(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "删除项目")
    public void delete(@PathVariable String id, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        projectService.delete(id);
    }
}
