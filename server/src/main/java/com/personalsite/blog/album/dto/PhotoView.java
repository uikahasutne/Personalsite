package com.personalsite.blog.album.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "相册照片；width/height 由服务端从媒体读取")
public record PhotoView(
        @Schema(description = "十进制字符串 ID") String id,
        @Schema(description = "所属相册 ID（十进制字符串）") String albumId,
        @Schema(description = "本地图片媒体 URL") String image,
        @Schema(description = "说明，最多 500 字符") String caption,
        @Schema(description = "图片宽度（像素，来自媒体）") int width,
        @Schema(description = "图片高度（像素，来自媒体）") int height,
        @Schema(description = "排序值，非负整数") int sortOrder,
        @Schema(description = "是否公开；所属相册未公开时同样不公开") boolean published,
        @Schema(description = "创建时间（UTC ISO-8601）") Instant createdAt,
        @Schema(description = "更新时间（UTC ISO-8601）") Instant updatedAt
) {
}
