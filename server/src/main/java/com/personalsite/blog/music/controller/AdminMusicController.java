package com.personalsite.blog.music.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.QueryParams;
import com.personalsite.blog.music.dto.MusicView;
import com.personalsite.blog.music.service.MusicService;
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
@RequestMapping("/api/v1/admin/music")
@Tag(name = "管理音乐", description = "管理员音乐收藏分页、详情、创建、替换与删除（需 ADMIN Bearer 令牌）")
@SecurityRequirement(name = "bearerAuth")
public class AdminMusicController {

    private static final Set<String> LIST_PARAMS = Set.of("page", "size");

    private final MusicService musicService;

    public AdminMusicController(MusicService musicService) {
        this.musicService = musicService;
    }

    @GetMapping
    @Operation(summary = "管理端音乐列表", description = "支持 page、size；含未公开，按 sortOrder 升序、createdAt 与 id 倒序")
    public PageResponse<MusicView> list(HttpServletRequest request) {
        QueryParams.rejectUnknown(request, LIST_PARAMS);
        return musicService.listAdmin(request.getParameter("page"), request.getParameter("size"));
    }

    @GetMapping("/{id}")
    @Operation(summary = "管理端音乐详情")
    public MusicView detail(@PathVariable String id, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return musicService.detailAdmin(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "创建音乐条目", description = "title、artist 必填 ≤150；album ≤150；cover 为本地媒体 URL 或空；audioUrl 与 externalUrl 至少一个合法 HTTPS 地址")
    public MusicView create(@RequestBody JsonNode body, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return musicService.create(body);
    }

    @PutMapping("/{id}")
    @Operation(summary = "替换音乐条目")
    public MusicView update(@PathVariable String id, @RequestBody JsonNode body, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return musicService.update(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "删除音乐条目")
    public void delete(@PathVariable String id, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        musicService.delete(id);
    }
}
