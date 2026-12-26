package com.personalsite.blog.media.service;

import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.media.domain.MediaAsset;
import com.personalsite.blog.media.dto.Media;
import com.personalsite.blog.media.mapper.MediaMapper;
import com.personalsite.blog.media.storage.StorageException;
import com.personalsite.blog.media.storage.StorageObjectExistsException;
import com.personalsite.blog.media.storage.StorageService;
import com.personalsite.blog.support.MediaFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.awt.Color;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MediaServiceTest {

    private static final String KEY = "0123456789abcdef0123456789abcdef";

    private MediaMapper mapper;
    private StorageService storage;
    private MediaReferenceChecker checker;
    private MediaCleanupService cleanupService;

    @BeforeEach
    void setUp() {
        mapper = mock(MediaMapper.class);
        storage = mock(StorageService.class);
        checker = mock(MediaReferenceChecker.class);
        cleanupService = mock(MediaCleanupService.class);
    }

    @Test
    void uploadCompensatesStoredObjectWhenMetadataInsertFails() {
        doStoreOk();
        when(mapper.insertMedia(any(MediaAsset.class))).thenThrow(new RuntimeException("db unavailable"));
        MediaService service = new MediaService(mapper, storage, List.of(checker), cleanupService);

        ApiException error = assertThrows(ApiException.class,
                () -> service.upload("photo.png", MediaFixtures.png(2, 2, Color.MAGENTA)));

        assertEquals(500, error.getStatus().value());
        assertEquals("INTERNAL_ERROR", error.getCode());
        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        verify(storage).put(keyCaptor.capture(), any(byte[].class));
        verify(storage).delete(keyCaptor.getValue());
        verify(mapper).insertMedia(any(MediaAsset.class));
    }

    @Test
    void uploadDoesNotWriteMetadataWhenStorageFails() {
        org.mockito.Mockito.doThrow(new StorageException("Unable to store media object"))
                .when(storage).put(anyString(), any(byte[].class));
        MediaService service = new MediaService(mapper, storage, List.of(checker), cleanupService);

        ApiException error = assertThrows(ApiException.class,
                () -> service.upload("photo.png", MediaFixtures.png(2, 2, Color.CYAN)));

        assertEquals("INTERNAL_ERROR", error.getCode());
        verify(mapper, never()).insertMedia(any(MediaAsset.class));
        verify(storage, never()).delete(anyString());
    }

    @Test
    void uploadRetriesKeyCollisionAndSanitizesOriginalName() {
        org.mockito.Mockito.doThrow(new StorageObjectExistsException("exists"))
                .doNothing()
                .when(storage).put(anyString(), any(byte[].class));
        when(mapper.insertMedia(any(MediaAsset.class))).thenAnswer(invocation -> {
            MediaAsset asset = invocation.getArgument(0);
            asset.setId(9L);
            return 1;
        });
        MediaService service = new MediaService(mapper, storage, List.of(checker), cleanupService);

        Media media = service.upload("C:\\fakepath\\图示.png", MediaFixtures.png(2, 2, Color.YELLOW));

        assertEquals("9", media.id());
        assertEquals("图示.png", media.originalName());
        assertEquals("image/png", media.mimeType());
        assertEquals(2, media.width());
        assertEquals(2, media.height());
        assertTrue(media.url().matches("^/api/v1/media/[0-9a-f]{32}$"), "fixed public media url");
        assertTrue(media.createdAt() != null);
        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        verify(storage, times(2)).put(keyCaptor.capture(), any(byte[].class));
        assertNotEquals(keyCaptor.getAllValues().get(0), keyCaptor.getAllValues().get(1),
                "collision must choose a new key, never overwrite");
    }

    @Test
    void uploadRejectsInvalidOriginalNamesBeforeStoring() {
        MediaService service = new MediaService(mapper, storage, List.of(checker), cleanupService);
        byte[] png = MediaFixtures.png(1, 1, Color.BLACK);
        for (String name : new String[]{null, "", "   ", ".", "..", "bad\u0000.png", "bad\nname.png",
                "a".repeat(256), "C:\\fakepath\\", "dir/"}) {
            ApiException error = assertThrows(ApiException.class, () -> service.upload(name, png),
                    "invalid name: " + name);
            assertEquals("VALIDATION_ERROR", error.getCode());
        }
        verify(storage, never()).put(anyString(), any(byte[].class));
        verify(mapper, never()).insertMedia(any(MediaAsset.class));
    }

    @Test
    void uploadRejectsEmptyOversizeAndInvalidImageBeforeStoring() {
        MediaService service = new MediaService(mapper, storage, List.of(checker), cleanupService);
        ApiException empty = assertThrows(ApiException.class, () -> service.upload("a.png", new byte[0]));
        assertEquals("INVALID_IMAGE", empty.getCode());
        ApiException oversize = assertThrows(ApiException.class,
                () -> service.upload("a.png", new byte[(int) ImageNormalizer.MAX_BYTES + 1]));
        assertEquals("FILE_TOO_LARGE", oversize.getCode());
        ApiException fake = assertThrows(ApiException.class,
                () -> service.upload("a.png", MediaFixtures.invalidText()));
        assertEquals("INVALID_IMAGE", fake.getCode());
        verify(storage, never()).put(anyString(), any(byte[].class));
        verify(mapper, never()).insertMedia(any(MediaAsset.class));
    }

    @Test
    void deleteRejectsReferencedMediaWithoutTouchingRowOrStorage() {
        MediaAsset asset = asset(7L, KEY);
        when(mapper.selectMediaByIdForUpdate(7L)).thenReturn(asset);
        when(checker.isReferenced(KEY, MediaService.mediaUrl(KEY))).thenReturn(true);
        MediaService service = new MediaService(mapper, storage, List.of(checker), cleanupService);

        ApiException error = assertThrows(ApiException.class, () -> service.delete("7"));

        assertEquals(409, error.getStatus().value());
        assertEquals("MEDIA_IN_USE", error.getCode());
        verify(mapper).selectMediaByIdForUpdate(7L);
        verify(mapper, never()).deleteMediaById(anyLong());
        verify(cleanupService, never()).enqueue(anyString(), any(LocalDateTime.class));
        verify(cleanupService, never()).cleanupAfterCommit(anyString());
        verify(storage, never()).delete(anyString());
    }

    @Test
    void deleteEnqueuesCleanupAndRunsItWhenNoTransactionIsActive() {
        MediaAsset asset = asset(7L, KEY);
        when(mapper.selectMediaByIdForUpdate(7L)).thenReturn(asset);
        when(checker.isReferenced(KEY, MediaService.mediaUrl(KEY))).thenReturn(false);
        when(mapper.deleteMediaById(7L)).thenReturn(1);
        MediaService service = new MediaService(mapper, storage, List.of(checker), cleanupService);

        service.delete("7");

        verify(mapper).deleteMediaById(7L);
        verify(cleanupService).enqueue(org.mockito.ArgumentMatchers.eq(KEY), any(LocalDateTime.class));
        verify(cleanupService).cleanupAfterCommit(KEY);
        verify(storage, never()).delete(anyString());
    }

    @Test
    void deleteDefersObjectCleanupUntilTransactionCommit() {
        MediaAsset asset = asset(7L, KEY);
        when(mapper.selectMediaByIdForUpdate(7L)).thenReturn(asset);
        when(checker.isReferenced(KEY, MediaService.mediaUrl(KEY))).thenReturn(false);
        when(mapper.deleteMediaById(7L)).thenReturn(1);
        MediaService service = new MediaService(mapper, storage, List.of(checker), cleanupService);

        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            service.delete("7");
            verify(cleanupService).enqueue(org.mockito.ArgumentMatchers.eq(KEY), any(LocalDateTime.class));
            verify(cleanupService, never()).cleanupAfterCommit(anyString());
            List<org.springframework.transaction.support.TransactionSynchronization> synchronizations =
                    org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations();
            assertEquals(1, synchronizations.size(), "one after-commit cleanup hook registered");
            synchronizations.forEach(org.springframework.transaction.support.TransactionSynchronization::afterCommit);
            verify(cleanupService).cleanupAfterCommit(KEY);
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void deleteMapsInvalidAndMissingIds() {
        MediaService service = new MediaService(mapper, storage, List.of(checker), cleanupService);
        ApiException invalid = assertThrows(ApiException.class, () -> service.delete("not-a-number"));
        assertEquals("VALIDATION_ERROR", invalid.getCode());
        when(mapper.selectMediaByIdForUpdate(99L)).thenReturn(null);
        ApiException missing = assertThrows(ApiException.class, () -> service.delete("99"));
        assertEquals(404, missing.getStatus().value());
        assertEquals("MEDIA_NOT_FOUND", missing.getCode());
        verify(cleanupService, never()).enqueue(anyString(), any(LocalDateTime.class));
    }

    @Test
    void listEscapesWildcardCharactersInQueryAndMapsMediaShape() {
        when(mapper.countMediaPage(null, "!%!_!!")).thenReturn(1L);
        when(mapper.selectMediaPage(null, "!%!_!!", 20, 0L)).thenReturn(List.of(asset(3L, KEY)));
        MediaService service = new MediaService(mapper, storage, List.of(checker), cleanupService);

        PageResponse<Media> page = service.list("1", "20", " %_! ");

        assertEquals(1, page.items().size());
        assertEquals(1, page.page());
        assertEquals(20, page.size());
        assertEquals(1L, page.total());
        Media media = page.items().get(0);
        assertEquals("3", media.id());
        assertEquals("/api/v1/media/" + KEY, media.url());
        assertEquals("image/png", media.mimeType());
        verify(mapper).countMediaPage(null, "!%!_!!");
        verify(mapper).selectMediaPage(null, "!%!_!!", 20, 0L);

        ApiException tooLong = assertThrows(ApiException.class,
                () -> service.list("1", "20", "x".repeat(101)));
        assertEquals("VALIDATION_ERROR", tooLong.getCode());
    }

    @Test
    void loadPublicValidatesKeyAndMapsMissingRowsOrPayload() {
        byte[] bytes = "bytes".getBytes(StandardCharsets.UTF_8);
        when(mapper.selectMediaByStorageKey(KEY)).thenReturn(asset(4L, KEY));
        when(storage.get(KEY)).thenReturn(bytes);
        MediaService service = new MediaService(mapper, storage, List.of(checker), cleanupService);

        MediaService.StoredMedia stored = service.load(KEY, false);
        assertEquals("image/png", stored.mimeType());
        assertEquals("bytes", new String(stored.bytes(), StandardCharsets.UTF_8));

        for (String badKey : new String[]{null, "", "abc", KEY.toUpperCase(),
                "0123456789abcdef0123456789abcde"}) {
            ApiException error = assertThrows(ApiException.class, () -> service.load(badKey, false));
            assertEquals("MEDIA_NOT_FOUND", error.getCode());
        }
        when(mapper.selectMediaByStorageKey("ffffffffffffffffffffffffffffffff")).thenReturn(null);
        ApiException missingRow = assertThrows(ApiException.class,
                () -> service.load("ffffffffffffffffffffffffffffffff", false));
        assertEquals("MEDIA_NOT_FOUND", missingRow.getCode());
        when(storage.get(KEY)).thenReturn(null);
        ApiException missingPayload = assertThrows(ApiException.class, () -> service.load(KEY, false));
        assertEquals("MEDIA_NOT_FOUND", missingPayload.getCode());
    }

    private void doStoreOk() {
        org.mockito.Mockito.doNothing().when(storage).put(anyString(), any(byte[].class));
    }

    private static MediaAsset asset(long id, String key) {
        MediaAsset asset = new MediaAsset();
        asset.setId(id);
        asset.setStorageKey(key);
        asset.setOriginalName("t07m-unit.png");
        asset.setMimeType("image/png");
        asset.setSizeBytes(123L);
        asset.setWidth(2);
        asset.setHeight(3);
        asset.setCreatedAt(LocalDateTime.of(2026, 12, 16, 8, 0, 0));
        return asset;
    }
}
