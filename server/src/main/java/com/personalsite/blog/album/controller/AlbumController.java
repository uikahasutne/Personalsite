package com.personalsite.blog.album.controller;

import com.personalsite.blog.album.dto.AlbumView;
import com.personalsite.blog.album.service.AlbumService;
import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.QueryParams;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

@RestController
@RequestMapping("/api/v1/albums")
@Tag(name = "相册", description = "公开相册列表与详情（仅已公开）")
public class AlbumController {

    private static final Set<String> LIST_PARAMS = Set.of("page", "size");

    private final AlbumService albumService;

    public AlbumController(AlbumService albumService) {
        this.albumService = albumService;
    }

    @GetMapping
    @Operation(summary = "公开相册列表", description = "支持 page、size；仅返回 published=true，按 sortOrder 升序、createdAt 与 id 倒序")
    public PageResponse<AlbumView> list(HttpServletRequest request) {
        QueryParams.rejectUnknown(request, LIST_PARAMS);
        return albumService.listPublic(request.getParameter("page"), request.getParameter("size"));
    }

    @GetMapping("/{id}")
    @Operation(summary = "公开相册详情", description = "未公开或不存在返回 404 RESOURCE_NOT_FOUND")
    public AlbumView detail(@PathVariable String id, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return albumService.detailPublic(id);
    }
}
