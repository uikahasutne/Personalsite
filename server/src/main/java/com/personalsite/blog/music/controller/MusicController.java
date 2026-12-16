package com.personalsite.blog.music.controller;

import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.QueryParams;
import com.personalsite.blog.music.dto.MusicView;
import com.personalsite.blog.music.service.MusicService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

@RestController
@RequestMapping("/api/v1/music")
@Tag(name = "音乐", description = "公开音乐收藏（仅已公开，按 sortOrder 升序、createdAt 与 id 倒序）")
public class MusicController {

    private static final Set<String> LIST_PARAMS = Set.of("page", "size");

    private final MusicService musicService;

    public MusicController(MusicService musicService) {
        this.musicService = musicService;
    }

    @GetMapping
    @Operation(summary = "公开音乐列表", description = "支持 page、size；仅返回 published=true")
    public PageResponse<MusicView> list(HttpServletRequest request) {
        QueryParams.rejectUnknown(request, LIST_PARAMS);
        return musicService.listPublic(request.getParameter("page"), request.getParameter("size"));
    }

    @GetMapping("/{id}")
    @Operation(summary = "公开音乐详情", description = "未公开或不存在返回 404 RESOURCE_NOT_FOUND")
    public MusicView detail(@PathVariable String id, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return musicService.detailPublic(id);
    }
}
