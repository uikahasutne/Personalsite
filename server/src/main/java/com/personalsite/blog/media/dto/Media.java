package com.personalsite.blog.media.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/**
 * BACKOFFICE Media shape: {id,originalName,mimeType,sizeBytes,width,height,url,createdAt}.
 * The local storage key is only exposed through the fixed public URL, never as a disk path.
 */
@Schema(description = "规范化图片媒体资源")
public record Media(
        @Schema(description = "十进制字符串 ID") String id,
        @Schema(description = "原始文件名（仅保留文件名部分，不含路径）") String originalName,
        @Schema(description = "规范化后的 MIME 类型：image/png 或 image/jpeg") String mimeType,
        @Schema(description = "规范化图片字节数") long sizeBytes,
        @Schema(description = "图片宽度（像素）") int width,
        @Schema(description = "图片高度（像素）") int height,
        @Schema(description = "固定访问地址 /api/v1/media/{key}") String url,
        @Schema(description = "创建时间（UTC ISO-8601）") Instant createdAt,
        String folder
) {
}
