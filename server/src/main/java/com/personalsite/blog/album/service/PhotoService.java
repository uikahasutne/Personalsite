package com.personalsite.blog.album.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.album.domain.Album;
import com.personalsite.blog.album.domain.Photo;
import com.personalsite.blog.album.dto.PhotoView;
import com.personalsite.blog.album.mapper.AlbumMapper;
import com.personalsite.blog.album.mapper.PhotoMapper;
import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.common.web.JsonFields;
import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.RequestParams;
import com.personalsite.blog.media.domain.MediaAsset;
import com.personalsite.blog.media.mapper.MediaMapper;
import com.personalsite.blog.media.service.MediaReferenceGuard;
import com.personalsite.blog.media.service.MediaUrls;
import com.personalsite.blog.music.service.MomentTimes;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class PhotoService {

    public static final int MAX_CAPTION = 500;
    private static final Set<String> ALLOWED = JsonFields.fields(
            "albumId", "image", "caption", "sortOrder", "published");

    private final PhotoMapper photoMapper;
    private final AlbumMapper albumMapper;
    private final MediaMapper mediaMapper;
    private final MediaReferenceGuard mediaReferenceGuard;

    public PhotoService(PhotoMapper photoMapper, AlbumMapper albumMapper, MediaMapper mediaMapper,
                        MediaReferenceGuard mediaReferenceGuard) {
        this.photoMapper = photoMapper;
        this.albumMapper = albumMapper;
        this.mediaMapper = mediaMapper;
        this.mediaReferenceGuard = mediaReferenceGuard;
    }

    @Transactional(readOnly = true)
    public PageResponse<PhotoView> listPublic(String pageRaw, String sizeRaw, String albumIdRaw) {
        int page = RequestParams.page(pageRaw);
        int size = RequestParams.size(sizeRaw);
        Long albumId = parseOptionalAlbumId(albumIdRaw);
        long total = photoMapper.countPublished(albumId);
        List<PhotoView> items = total == 0 ? List.of()
                : photoMapper.selectPublishedPage(albumId, size, (long) (page - 1) * size).stream()
                        .map(PhotoService::toView).toList();
        return new PageResponse<>(items, page, size, total);
    }

    @Transactional(readOnly = true)
    public PhotoView detailPublic(String idRaw) {
        Long id = RequestParams.requiredId(idRaw);
        Photo photo = photoMapper.selectPublishedPhotoById(id);
        if (photo == null) {
            throw ApiException.resourceNotFound();
        }
        return toView(photo);
    }

    @Transactional(readOnly = true)
    public PageResponse<PhotoView> listAdmin(String pageRaw, String sizeRaw, String albumIdRaw) {
        int page = RequestParams.page(pageRaw);
        int size = RequestParams.size(sizeRaw);
        Long albumId = parseOptionalAlbumId(albumIdRaw);
        long total = photoMapper.countAdmin(albumId);
        List<PhotoView> items = total == 0 ? List.of()
                : photoMapper.selectAdminPage(albumId, size, (long) (page - 1) * size).stream()
                        .map(PhotoService::toView).toList();
        return new PageResponse<>(items, page, size, total);
    }

    @Transactional(readOnly = true)
    public PhotoView detailAdmin(String idRaw) {
        return toView(requireExisting(RequestParams.requiredId(idRaw)));
    }

    @Transactional
    public PhotoView create(JsonNode body) {
        ValidatedPhoto input = validate(body);
        // Shared lock on the album first (album delete locks the album row exclusively), then the
        // media row in the shared media lock order, then read dimensions from the locked row.
        Album album = albumMapper.lockAlbumForShare(input.albumId());
        if (album == null) {
            throw ApiException.validation();
        }
        mediaReferenceGuard.lockAndRequireExisting(Set.of(input.mediaKey()));
        MediaAsset media = mediaMapper.selectMediaByStorageKeyForUpdate(input.mediaKey());
        if (media == null) {
            throw ApiException.validation();
        }
        LocalDateTime now = MomentTimes.nowUtc();
        Photo photo = new Photo();
        photo.setAlbumId(album.getId());
        photo.setImage(input.image());
        photo.setCaption(input.caption());
        photo.setWidth(media.getWidth());
        photo.setHeight(media.getHeight());
        photo.setSortOrder(input.sortOrder());
        photo.setPublished(input.published());
        photo.setCreatedAt(now);
        photo.setUpdatedAt(now);
        photoMapper.insertPhoto(photo);
        if (photo.getId() == null) {
            throw new IllegalStateException("Photo insert returned no id");
        }
        return toView(photo);
    }

    @Transactional
    public PhotoView update(String idRaw, JsonNode body) {
        Long id = RequestParams.requiredId(idRaw);
        ValidatedPhoto input = validate(body);
        Photo existing = requireExisting(id);
        Album album = albumMapper.lockAlbumForShare(input.albumId());
        if (album == null) {
            throw ApiException.validation();
        }
        mediaReferenceGuard.lockAndRequireExisting(Set.of(input.mediaKey()));
        MediaAsset media = mediaMapper.selectMediaByStorageKeyForUpdate(input.mediaKey());
        if (media == null) {
            throw ApiException.validation();
        }
        existing.setAlbumId(album.getId());
        existing.setImage(input.image());
        existing.setCaption(input.caption());
        existing.setWidth(media.getWidth());
        existing.setHeight(media.getHeight());
        existing.setSortOrder(input.sortOrder());
        existing.setPublished(input.published());
        existing.setUpdatedAt(MomentTimes.nowUtc());
        if (photoMapper.updatePhoto(existing) != 1) {
            throw ApiException.resourceNotFound();
        }
        return toView(existing);
    }

    @Transactional
    public void delete(String idRaw) {
        Long id = RequestParams.requiredId(idRaw);
        requireExisting(id);
        if (photoMapper.deletePhotoById(id) != 1) {
            throw ApiException.resourceNotFound();
        }
    }

    private Photo requireExisting(Long id) {
        Photo photo = photoMapper.selectPhotoById(id);
        if (photo == null) {
            throw ApiException.resourceNotFound();
        }
        return photo;
    }

    private static Long parseOptionalAlbumId(String raw) {
        if (raw == null) {
            return null;
        }
        if (raw.isEmpty()) {
            throw ApiException.validation();
        }
        return RequestParams.requiredId(raw);
    }

    record ValidatedPhoto(long albumId, String image, String mediaKey, String caption, int sortOrder,
                          boolean published) {
    }

    static ValidatedPhoto validate(JsonNode body) {
        JsonFields.requireObject(body);
        for (String name : iterableNames(body)) {
            if (!ALLOWED.contains(name)) {
                throw ApiException.validation();
            }
        }
        String albumIdRaw = JsonFields.requireText(body, "albumId");
        if (albumIdRaw.isEmpty()) {
            throw ApiException.validation();
        }
        long albumId = RequestParams.requiredId(albumIdRaw);
        Set<String> mediaKeys = new LinkedHashSet<>();
        String image = JsonFields.requiredMedia(body, "image", mediaKeys);
        String mediaKey = MediaUrls.keyFromExactUrl(image);
        if (mediaKey == null || mediaKeys.size() != 1) {
            throw ApiException.validation();
        }
        String caption = body.has("caption") ? JsonFields.optionalTrimmed(body, "caption", MAX_CAPTION) : "";
        JsonFields.SortPublish sp = JsonFields.sortAndPublish(body, 0, false);
        return new ValidatedPhoto(albumId, image, mediaKey, caption, sp.sortOrder(), sp.published());
    }

    private static Iterable<String> iterableNames(JsonNode body) {
        List<String> names = new java.util.ArrayList<>();
        body.fieldNames().forEachRemaining(names::add);
        return names;
    }

    static PhotoView toView(Photo p) {
        return new PhotoView(String.valueOf(p.getId()), String.valueOf(p.getAlbumId()), p.getImage(),
                p.getCaption() == null ? "" : p.getCaption(), p.getWidth(), p.getHeight(), p.getSortOrder(),
                p.isPublished(), MomentTimes.toInstant(p.getCreatedAt()), MomentTimes.toInstant(p.getUpdatedAt()));
    }
}
