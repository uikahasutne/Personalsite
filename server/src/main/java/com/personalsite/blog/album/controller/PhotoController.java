package com.personalsite.blog.album.controller;

import com.personalsite.blog.album.dto.PhotoView;
import com.personalsite.blog.album.service.PhotoService;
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
@RequestMapping("/api/v1/photos")
@Tag(name = "照片", description = "公开照片（仅已公开且所属相册已公开）")
public class PhotoController {

    private static final Set<String> LIST_PARAMS = Set.of("page", "size", "albumId");

    private final PhotoService photoService;

    public PhotoController(PhotoService photoService) {
        this.photoService = photoService;
    }

    @GetMapping
    @Operation(summary = "公开照片列表", description = "支持 page、size、albumId（十进制字符串筛选）；所属相册未公开时不返回")
    public PageResponse<PhotoView> list(HttpServletRequest request) {
        QueryParams.rejectUnknown(request, LIST_PARAMS);
        return photoService.listPublic(request.getParameter("page"), request.getParameter("size"),
                request.getParameter("albumId"));
    }

    @GetMapping("/{id}")
    @Operation(summary = "公开照片详情", description = "照片或其相册未公开、或不存在均返回 404 RESOURCE_NOT_FOUND")
    public PhotoView detail(@PathVariable String id, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return photoService.detailPublic(id);
    }
}
