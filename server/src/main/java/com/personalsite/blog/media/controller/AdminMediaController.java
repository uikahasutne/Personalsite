package com.personalsite.blog.media.controller;

import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.media.dto.Media;
import com.personalsite.blog.media.service.ImageNormalizer;
import com.personalsite.blog.media.service.MediaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/admin/media")
@Tag(name = "管理媒体", description = "管理员图片上传、分页筛选与删除（需 ADMIN Bearer 令牌）")
@SecurityRequirement(name = "bearerAuth")
public class AdminMediaController {

    private static final Set<String> LIST_PARAMS = Set.of("page", "size", "q", "folder");

    private final MediaService mediaService;

    public AdminMediaController(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    @GetMapping
    @Operation(summary = "管理端媒体列表", description = "支持 page、size、q（按原始文件名筛选）；按 created_at 与 id 倒序分页")
    public PageResponse<Media> list(HttpServletRequest request) {
        rejectUnknownParams(request, LIST_PARAMS);
        return mediaService.list(
                request.getParameter("page"),
                request.getParameter("size"),
                request.getParameter("q"), request.getParameter("folder"));
    }

    @PutMapping("/{id}/folder")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void move(@PathVariable String id, @RequestParam String folder) {
        mediaService.move(id, folder);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "上传图片", description = "multipart/form-data 仅接受单个 file；PNG/JPEG，至多 8 MiB、每边 8192 像素、总像素 2000 万；解码重编码去元数据后返回 201 Media")
    public Media upload(
            @Parameter(description = "单个图片文件字段 file（PNG/JPEG）")
            @RequestParam(value = "file", required = false) MultipartFile file,
            HttpServletRequest request) {
        if (!(request instanceof MultipartHttpServletRequest multipart)) {
            throw ApiException.unsupportedMediaType();
        }
        // Only the single file part and optional folder are allowed.
        rejectUnknownParams(multipart, Set.of("folder"));
        Map<String, List<MultipartFile>> fileMap = multipart.getMultiFileMap();
        int totalFiles = fileMap.values().stream().mapToInt(List::size).sum();
        if (totalFiles != 1 || !fileMap.containsKey("file")) {
            throw ApiException.validation();
        }
        MultipartFile uploaded = fileMap.get("file").get(0);
        if (file == null) {
            file = uploaded;
        }
        if (uploaded.isEmpty()) {
            throw ApiException.invalidImage();
        }
        if (uploaded.getSize() > ImageNormalizer.MAX_BYTES) {
            throw ApiException.fileTooLarge();
        }
        byte[] bytes;
        try {
            bytes = uploaded.getBytes();
        } catch (IOException ex) {
            throw ApiException.invalidImage();
        }
        String folder = request.getParameter("folder");
        return mediaService.upload(uploaded.getOriginalFilename(), bytes, folder == null ? "OTHER" : folder);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "删除媒体", description = "成功 204；被文章（含草稿）或配置引用时 409 MEDIA_IN_USE；不存在 404 MEDIA_NOT_FOUND")
    public void delete(@PathVariable String id, HttpServletRequest request) {
        rejectUnknownParams(request, Set.of());
        mediaService.delete(id);
    }

    private static void rejectUnknownParams(HttpServletRequest request, Set<String> allowed) {
        for (Map.Entry<String, String[]> entry : request.getParameterMap().entrySet()) {
            String name = entry.getKey();
            String[] values = entry.getValue();
            if (!allowed.contains(name) || values == null || values.length != 1) {
                throw ApiException.validation();
            }
        }
    }
}
