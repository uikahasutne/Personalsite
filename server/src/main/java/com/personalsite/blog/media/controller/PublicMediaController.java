package com.personalsite.blog.media.controller;

import com.personalsite.blog.media.service.MediaService;
import jakarta.servlet.http.HttpServletRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/media")
@Tag(name = "媒体资源", description = "私密稿专用图片仅管理员可读")
public class PublicMediaController {

    private final MediaService mediaService;

    public PublicMediaController(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    @GetMapping("/{key}")
    @Operation(summary = "获取规范化图片", description = "仅返回规范化 PNG/JPEG 字节；key 为小写 32 位随机十六进制串；不存在 404 MEDIA_NOT_FOUND")
    public ResponseEntity<byte[]> get(@PathVariable String key, HttpServletRequest request) {
        MediaService.StoredMedia image = mediaService.load(key, request.isUserInRole("ADMIN"));
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(image.mimeType());
        } catch (RuntimeException ex) {
            throw com.personalsite.blog.common.error.ApiException.internalError();
        }
        return ResponseEntity.ok()
                .contentType(mediaType)
                .contentLength(image.bytes().length)
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(image.bytes());
    }
}
