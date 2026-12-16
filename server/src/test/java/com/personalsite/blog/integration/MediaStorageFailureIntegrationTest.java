package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.media.service.MediaCleanupService;
import com.personalsite.blog.media.storage.LocalStorageService;
import com.personalsite.blog.media.storage.StorageException;
import com.personalsite.blog.media.storage.StorageService;
import com.personalsite.blog.support.LocalTestEnvironment;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Storage fault regressions: an upload storage write/read failure maps to the unified response
 * without leaking metadata, and a post-commit delete cleanup failure is recorded in the durable
 * media_cleanup_task outbox so a later retry physically removes the object.
 * Only the test's temporary storage directory is used.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.auth.rate-limit.max-attempts=1000",
                "app.auth.rate-limit.window=PT1M"
        })
@ContextConfiguration(initializers = LocalTestEnvironment.Initializer.class)
@Import(MediaStorageFailureIntegrationTest.FlakyStorageConfig.class)
class MediaStorageFailureIntegrationTest extends MediaIntegrationSupport {

    private static final Path STORAGE_DIR = createTempStorageDir();

    @DynamicPropertySource
    static void mediaStorageProperties(DynamicPropertyRegistry registry) {
        registry.add("app.media.storage-dir", STORAGE_DIR::toString);
    }

    @Autowired
    private ControllableStorageService controllableStorage;

    @Autowired
    private MediaCleanupService mediaCleanupService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final List<String> trackedKeys = new ArrayList<>();

    @AfterEach
    void resetStorageAndCleanupOwnTasks() {
        if (controllableStorage != null) {
            controllableStorage.resetFailures();
        }
        for (String key : trackedKeys) {
            jdbcTemplate.update("DELETE FROM media_cleanup_task WHERE storage_key = ?", key);
            try {
                storageService.delete(key);
            } catch (RuntimeException ignored) {
                // Temporary directory is removed after the class.
            }
        }
        trackedKeys.clear();
    }

    @AfterAll
    static void removeTempStorageDir() {
        try (var walk = Files.walk(STORAGE_DIR)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // Best-effort cleanup of class temp directory.
                }
            });
        } catch (IOException ignored) {
            // Best-effort cleanup of class temp directory.
        }
    }

    @Test
    void postCommitCleanupFailureIsRecordedAndRetryRemovesObjectAfterRecovery() {
        ResponseEntity<JsonNode> uploaded = uploadPng(uniqueName("cleanup-failure.png"), 2, 2);
        assertEquals(201, uploaded.getStatusCode().value(), "upload status");
        String mediaId = uploaded.getBody().path("id").asText();
        String mediaUrl = uploaded.getBody().path("url").asText();
        String mediaKey = keyFromUrl(mediaUrl);
        trackedKeys.add(mediaKey);

        controllableStorage.failDelete = true;
        ResponseEntity<JsonNode> deleted = deleteJson(ADMIN_MEDIA + "/" + mediaId, adminToken);
        assertEquals(204, deleted.getStatusCode().value(), "delete succeeds with durable cleanup record");
        assertNull(deleted.getBody(), "204 has no body");

        assertEquals(0, mediaRowCount(mediaId), "metadata row deleted and committed");
        assertEquals(404, getJson(PUBLIC_MEDIA + "/" + mediaKey, null).getStatusCode().value(),
                "deleted metadata is not public");
        Map<String, Object> task = jdbcTemplate.queryForMap(
                "SELECT attempts, last_error FROM media_cleanup_task WHERE storage_key = ?", mediaKey);
        assertEquals(1, ((Number) task.get("attempts")).intValue(), "one failed attempt recorded");
        assertEquals("StorageException", task.get("last_error"), "error type recorded without path");
        assertNotNull(controllableStorage.get(mediaKey), "file remains until cleanup succeeds");

        // A retry while storage still fails keeps the record and increments attempts.
        controllableStorage.failDelete = true;
        mediaCleanupService.retryPending();
        assertEquals(1, cleanupTaskRows(mediaKey), "task remains recoverable after failed retry");
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT attempts FROM media_cleanup_task WHERE storage_key = ?", Integer.class, mediaKey),
                "attempt counter incremented");
        assertNotNull(controllableStorage.get(mediaKey), "file still present while storage fails");

        // Once storage recovers, the same retry path removes the file and clears the task.
        controllableStorage.failDelete = false;
        int cleaned = mediaCleanupService.retryPending();
        assertTrueCleaned(cleaned);
        assertEquals(0, cleanupTaskRows(mediaKey), "cleanup task cleared after successful retry");
        assertNull(controllableStorage.get(mediaKey), "stored object removed after recovery");
        assertEquals(404, getJson(PUBLIC_MEDIA + "/" + mediaKey, null).getStatusCode().value(),
                "media stays not found");
    }

    /**
     * Regression for the post-commit cleanup transaction defect: cleanupAfterCommit is invoked
     * from Spring's afterCommit callback while the committed caller transaction's resources and
     * synchronization list are still bound. Task deletion and failure recording must run in
     * their own REQUIRES_NEW transaction that is actually committed.
     */
    @Test
    void postCommitTaskRemovalAndFailureRecordCommitInIndependentTransactions() {
        // (a) Successful object delete triggered from a real afterCommit callback. The cleanup
        // hook is registered inside a caller transaction; its task deletion must commit on its
        // own, independent of the already-committed caller transaction.
        ResponseEntity<JsonNode> uploaded = uploadPng(uniqueName("independent-tx-success.png"), 2, 2);
        assertEquals(201, uploaded.getStatusCode().value(), "upload status");
        String mediaId = uploaded.getBody().path("id").asText();
        String successKey = keyFromUrl(uploaded.getBody().path("url").asText());
        trackedKeys.add(successKey);

        TransactionTemplate outer = new TransactionTemplate(transactionManager);
        AtomicReference<Boolean> callbackRan = new AtomicReference<>(false);
        outer.executeWithoutResult(status -> {
            jdbcTemplate.update("INSERT INTO media_cleanup_task (storage_key, attempts, created_at, updated_at) "
                    + "VALUES (?, 0, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3)) "
                    + "ON DUPLICATE KEY UPDATE updated_at = updated_at", successKey);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    callbackRan.set(true);
                    mediaCleanupService.cleanupAfterCommit(successKey);
                }
            });
        });
        assertTrue(callbackRan.get(), "afterCommit callback ran");
        // Object gone and the task row deleted in an independent committed transaction.
        assertEquals(0, cleanupTaskRows(successKey), "task deletion committed independently");
        assertNull(controllableStorage.get(successKey), "stored object removed");
        assertEquals(1, mediaRowCount(mediaId), "uploaded metadata untouched by direct cleanup hook");

        // (b) Real HTTP delete: after-commit storage failure must durably record attempts/last_error
        // in an independently committed transaction and stay retryable.
        ResponseEntity<JsonNode> failed = uploadPng(uniqueName("independent-tx-failure.png"), 2, 2);
        assertEquals(201, failed.getStatusCode().value(), "upload status");
        String failedId = failed.getBody().path("id").asText();
        String failKey = keyFromUrl(failed.getBody().path("url").asText());
        trackedKeys.add(failKey);
        controllableStorage.failDelete = true;
        ResponseEntity<JsonNode> deleted = deleteJson(ADMIN_MEDIA + "/" + failedId, adminToken);
        assertEquals(204, deleted.getStatusCode().value(), "delete succeeds with cleanup record");
        Map<String, Object> task = jdbcTemplate.queryForMap(
                "SELECT attempts, last_error FROM media_cleanup_task WHERE storage_key = ?", failKey);
        assertEquals(1, ((Number) task.get("attempts")).intValue(), "failure attempt durably recorded");
        assertEquals("StorageException", task.get("last_error"), "failure type durably recorded");
        assertNotNull(controllableStorage.get(failKey), "object kept while storage fails");
    }

    @Test
    void uploadStorageWriteFailureReturnsInternalErrorAndPersistsNoMetadata() {
        controllableStorage.failPut = true;
        String originalName = uniqueName("upload-failure.png");
        ResponseEntity<JsonNode> response = upload(originalName, "image/png",
                com.personalsite.blog.support.MediaFixtures.png(1, 1, java.awt.Color.RED), adminToken);
        assertError(response, 500, "INTERNAL_ERROR");
        controllableStorage.failPut = false;

        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM media WHERE original_name = ?", Integer.class, originalName),
                "no media metadata persisted when storage write fails");
    }

    @Test
    void publicReadStorageFailureReturnsInternalErrorAndRecovers() {
        ResponseEntity<JsonNode> uploaded = uploadPng(uniqueName("read-failure.png"), 2, 2);
        assertEquals(201, uploaded.getStatusCode().value(), "upload status");
        String mediaUrl = uploaded.getBody().path("url").asText();
        String mediaKey = keyFromUrl(mediaUrl);
        trackedKeys.add(mediaKey);

        controllableStorage.failGet = true;
        ResponseEntity<JsonNode> failed = getJson(PUBLIC_MEDIA + "/" + mediaKey, null);
        assertError(failed, 500, "INTERNAL_ERROR");
        controllableStorage.failGet = false;

        ResponseEntity<byte[]> recovered = getMediaBytes(mediaUrl);
        assertEquals(200, recovered.getStatusCode().value(), "public read recovers after storage recovers");
        assertNotNull(recovered.getBody());
    }

    private void assertTrueCleaned(int cleaned) {
        assertEquals(true, cleaned >= 1, "expected at least the tracked task to be cleaned");
    }

    private int mediaRowCount(String mediaId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM media WHERE id = ?", Integer.class, Long.valueOf(mediaId));
        return count == null ? 0 : count;
    }

    private int cleanupTaskRows(String storageKey) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM media_cleanup_task WHERE storage_key = ?", Integer.class, storageKey);
        return count == null ? 0 : count;
    }

    private static Path createTempStorageDir() {
        try {
            return Files.createTempDirectory("t07s-media-failure-it-");
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to create temp media storage dir", ex);
        }
    }

    @TestConfiguration
    static class FlakyStorageConfig {
        @Bean
        @Primary
        ControllableStorageService controllableStorageService() {
            return new ControllableStorageService(STORAGE_DIR.toString());
        }
    }

    static class ControllableStorageService implements StorageService {

        private final LocalStorageService delegate;
        volatile boolean failPut;
        volatile boolean failGet;
        volatile boolean failDelete;

        ControllableStorageService(String storageDir) {
            this.delegate = new LocalStorageService(storageDir);
        }

        void resetFailures() {
            failPut = false;
            failGet = false;
            failDelete = false;
        }

        @Override
        public void put(String key, byte[] content) {
            if (failPut) {
                throw new StorageException("Unable to store media object");
            }
            delegate.put(key, content);
        }

        @Override
        public byte[] get(String key) {
            if (failGet) {
                throw new StorageException("Unable to read media object");
            }
            return delegate.get(key);
        }

        @Override
        public boolean delete(String key) {
            if (failDelete) {
                throw new StorageException("Unable to delete media object");
            }
            return delegate.delete(key);
        }

        @Override
        public boolean exists(String key) {
            return delegate.exists(key);
        }
    }
}
