package com.personalsite.blog.album.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.album.domain.Album;
import com.personalsite.blog.album.dto.AlbumView;
import com.personalsite.blog.album.mapper.AlbumMapper;
import com.personalsite.blog.album.mapper.PhotoMapper;
import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.common.web.JsonFields;
import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.RequestParams;
import com.personalsite.blog.media.service.MediaReferenceGuard;
import com.personalsite.blog.music.service.MomentTimes;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
public class AlbumService {

    public static final int MAX_TITLE = 150;
    public static final int MAX_DESCRIPTION = 5000;
    private static final Set<String> ALLOWED = JsonFields.fields(
            "title", "description", "cover", "sortOrder", "published");

    private final AlbumMapper albumMapper;
    private final PhotoMapper photoMapper;
    private final MediaReferenceGuard mediaReferenceGuard;

    public AlbumService(AlbumMapper albumMapper, PhotoMapper photoMapper, MediaReferenceGuard mediaReferenceGuard) {
        this.albumMapper = albumMapper;
        this.photoMapper = photoMapper;
        this.mediaReferenceGuard = mediaReferenceGuard;
    }

    @Transactional(readOnly = true)
    public PageResponse<AlbumView> listPublic(String pageRaw, String sizeRaw) {
        int page = RequestParams.page(pageRaw);
        int size = RequestParams.size(sizeRaw);
        long total = albumMapper.countPublished();
        List<AlbumView> items = total == 0 ? List.of()
                : albumMapper.selectPublishedPage(size, (long) (page - 1) * size).stream().map(AlbumService::toView).toList();
        return new PageResponse<>(items, page, size, total);
    }

    @Transactional(readOnly = true)
    public AlbumView detailPublic(String idRaw) {
        Long id = RequestParams.requiredId(idRaw);
        Album album = albumMapper.selectPublishedById(id);
        if (album == null) {
            throw ApiException.resourceNotFound();
        }
        return toView(album);
    }

    @Transactional(readOnly = true)
    public PageResponse<AlbumView> listAdmin(String pageRaw, String sizeRaw) {
        int page = RequestParams.page(pageRaw);
        int size = RequestParams.size(sizeRaw);
        long total = albumMapper.countAdmin();
        List<AlbumView> items = total == 0 ? List.of()
                : albumMapper.selectAdminPage(size, (long) (page - 1) * size).stream().map(AlbumService::toView).toList();
        return new PageResponse<>(items, page, size, total);
    }

    @Transactional(readOnly = true)
    public AlbumView detailAdmin(String idRaw) {
        return toView(requireExisting(RequestParams.requiredId(idRaw)));
    }

    @Transactional
    public AlbumView create(JsonNode body) {
        ValidatedAlbum input = validate(body);
        mediaReferenceGuard.lockAndRequireExisting(input.mediaKeys());
        LocalDateTime now = MomentTimes.nowUtc();
        Album album = new Album();
        apply(album, input);
        album.setCreatedAt(now);
        album.setUpdatedAt(now);
        albumMapper.insertAlbum(album);
        if (album.getId() == null) {
            throw new IllegalStateException("Album insert returned no id");
        }
        return toView(album);
    }

    @Transactional
    public AlbumView update(String idRaw, JsonNode body) {
        Long id = RequestParams.requiredId(idRaw);
        ValidatedAlbum input = validate(body);
        Album existing = requireExisting(id);
        mediaReferenceGuard.lockAndRequireExisting(input.mediaKeys());
        apply(existing, input);
        existing.setUpdatedAt(MomentTimes.nowUtc());
        if (albumMapper.updateAlbum(existing) != 1) {
            throw ApiException.resourceNotFound();
        }
        return toView(existing);
    }

    /**
     * Deletes an album only when it has no photos. The album row is locked first (serializing
     * against concurrent photo inserts, which take a shared lock on the album) and the foreign
     * key ON DELETE RESTRICT is the final backstop mapped to 409 RESOURCE_IN_USE.
     */
    @Transactional
    public void delete(String idRaw) {
        Long id = RequestParams.requiredId(idRaw);
        Album existing = albumMapper.selectAlbumByIdForUpdate(id);
        if (existing == null) {
            throw ApiException.resourceNotFound();
        }
        if (photoMapper.countByAlbumId(id) > 0) {
            throw ApiException.resourceInUse();
        }
        try {
            if (albumMapper.deleteAlbumById(id) != 1) {
                throw ApiException.resourceNotFound();
            }
        } catch (DataAccessException ex) {
            throw ApiException.resourceInUse();
        }
    }

    private Album requireExisting(Long id) {
        Album album = albumMapper.selectAlbumById(id);
        if (album == null) {
            throw ApiException.resourceNotFound();
        }
        return album;
    }

    private static void apply(Album album, ValidatedAlbum input) {
        album.setTitle(input.title());
        album.setDescription(input.description());
        album.setCover(input.cover());
        album.setSortOrder(input.sortOrder());
        album.setPublished(input.published());
    }

    record ValidatedAlbum(String title, String description, String cover, int sortOrder, boolean published,
                          Set<String> mediaKeys) {
    }

    static ValidatedAlbum validate(JsonNode body) {
        JsonFields.requireObject(body);
        for (String name : iterableNames(body)) {
            if (!ALLOWED.contains(name)) {
                throw ApiException.validation();
            }
        }
        String title = JsonFields.requireTrimmed(body, "title", MAX_TITLE);
        String description = body.has("description")
                ? JsonFields.optionalTrimmed(body, "description", MAX_DESCRIPTION) : "";
        Set<String> mediaKeys = new java.util.LinkedHashSet<>();
        String cover = body.has("cover") ? JsonFields.optionalMedia(body, "cover", mediaKeys) : "";
        JsonFields.SortPublish sp = JsonFields.sortAndPublish(body, 0, false);
        return new ValidatedAlbum(title, description, cover, sp.sortOrder(), sp.published(), Set.copyOf(mediaKeys));
    }

    private static Iterable<String> iterableNames(JsonNode body) {
        List<String> names = new java.util.ArrayList<>();
        body.fieldNames().forEachRemaining(names::add);
        return names;
    }

    static AlbumView toView(Album a) {
        return new AlbumView(String.valueOf(a.getId()), a.getTitle(),
                a.getDescription() == null ? "" : a.getDescription(), a.getCover() == null ? "" : a.getCover(),
                a.getSortOrder(), a.isPublished(), MomentTimes.toInstant(a.getCreatedAt()),
                MomentTimes.toInstant(a.getUpdatedAt()));
    }
}
