package com.personalsite.blog.common.web;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * Shared pagination envelope: {items, page, size, total}. Page numbers start at 1.
 */
public record PageResponse<T>(
        @Schema(description = "当前页数据") List<T> items,
        @Schema(description = "当前页码，从 1 开始") int page,
        @Schema(description = "每页数量，默认 20，最大 100") int size,
        @Schema(description = "符合条件的总数量") long total
) {
}
