package com.personalsite.blog.album.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.album.dto.AlbumView;
import com.personalsite.blog.album.service.AlbumService;
import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.QueryParams;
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
@RequestMapping("/api/v1/admin/albums")
@Tag(name = "管理相册", description = "管理员相册分页、详情、创建、替换与删除（需 ADMIN Bearer 令牌）")
@SecurityRequirement(name = "bearerAuth")
public class AdminAlbumController {

    private static final Set<String> LIST_PARAMS = Set.of("page", "size");

    private final AlbumService albumService;

    public AdminAlbumController(AlbumService albumService) {
        this.albumService = albumService;
    }

    @GetMapping
    @Operation(summary = "管理端相册列表", description = "支持 page、size；含未公开，按 sortOrder 升序、createdAt 与 id 倒序")
    public PageResponse<AlbumView> list(HttpServletRequest request) {
        QueryParams.rejectUnknown(request, LIST_PARAMS);
        return albumService.listAdmin(request.getParameter("page"), request.getParameter("size"));
    }

    @GetMapping("/{id}")
    @Operation(summary = "管理端相册详情")
    public AlbumView detail(@PathVariable String id, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return albumService.detailAdmin(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "创建相册", description = "title 必填 ≤150；description ≤5000；cover 为本地媒体 URL 或空；201 返回 Album")
    public AlbumView create(@RequestBody JsonNode body, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return albumService.create(body);
    }

    @PutMapping("/{id}")
    @Operation(summary = "替换相册")
    public AlbumView update(@PathVariable String id, @RequestBody JsonNode body, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return albumService.update(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "删除相册", description = "成功 204；相册内仍有照片（无论是否公开）返回 409 RESOURCE_IN_USE；不存在 404 RESOURCE_NOT_FOUND")
    public void delete(@PathVariable String id, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        albumService.delete(id);
    }
}
