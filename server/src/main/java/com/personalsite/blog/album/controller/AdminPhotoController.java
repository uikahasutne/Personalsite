package com.personalsite.blog.album.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.album.dto.PhotoView;
import com.personalsite.blog.album.service.PhotoService;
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
@RequestMapping("/api/v1/admin/photos")
@Tag(name = "管理照片", description = "管理员照片分页、详情、创建、替换与删除（需 ADMIN Bearer 令牌）")
@SecurityRequirement(name = "bearerAuth")
public class AdminPhotoController {

    private static final Set<String> LIST_PARAMS = Set.of("page", "size", "albumId");

    private final PhotoService photoService;

    public AdminPhotoController(PhotoService photoService) {
        this.photoService = photoService;
    }

    @GetMapping
    @Operation(summary = "管理端照片列表", description = "支持 page、size、albumId 筛选；含未公开，按 sortOrder 升序、createdAt 与 id 倒序")
    public PageResponse<PhotoView> list(HttpServletRequest request) {
        QueryParams.rejectUnknown(request, LIST_PARAMS);
        return photoService.listAdmin(request.getParameter("page"), request.getParameter("size"),
                request.getParameter("albumId"));
    }

    @GetMapping("/{id}")
    @Operation(summary = "管理端照片详情")
    public PhotoView detail(@PathVariable String id, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return photoService.detailAdmin(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "创建照片", description = "albumId 必须指向存在的相册；image 为本地媒体 URL，width/height 从锁定读取的媒体行获取，忽略客户端尺寸")
    public PhotoView create(@RequestBody JsonNode body, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return photoService.create(body);
    }

    @PutMapping("/{id}")
    @Operation(summary = "替换照片")
    public PhotoView update(@PathVariable String id, @RequestBody JsonNode body, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return photoService.update(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "删除照片")
    public void delete(@PathVariable String id, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        photoService.delete(id);
    }
}
