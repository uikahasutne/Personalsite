package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.personalsite.blog.article.dto.AdminArticleDetail;
import com.personalsite.blog.article.dto.ArticleEditRequest;
import com.personalsite.blog.article.service.AdminArticleService;
import com.personalsite.blog.media.service.MediaService;
import com.personalsite.blog.settings.dto.SiteSettings;
import com.personalsite.blog.settings.service.SettingsService;
import com.personalsite.blog.support.LocalTestEnvironment;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Real multi-threaded, multi-transaction concurrency and rollback tests against the isolated
 * MySQL database and a temporary storage directory. Verifies the consistent media lock order
 * between settings saves, article writes and media deletion, plus deferred object cleanup.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.auth.rate-limit.max-attempts=1000",
                "app.auth.rate-limit.window=PT1M"
        })
@ContextConfiguration(initializers = LocalTestEnvironment.Initializer.class)
class MediaConcurrencyIntegrationTest extends SettingsIntegrationSupport {

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private SettingsService settingsService;

    @Autowired
    private AdminArticleService adminArticleService;

    @Autowired
    private MediaService mediaService;

    @Test
    void settingsSaveHoldingMediaLockWinsAndDeleteIsRejected() throws Exception {
        ResponseEntity<JsonNode> uploaded = uploadPng(uniqueName("race-settings-win.png"), 2, 2);
        assertEquals(201, uploaded.getStatusCode().value());
        String mediaId = uploaded.getBody().path("id").asText();
        String mediaUrl = uploaded.getBody().path("url").asText();

        JsonNode before = currentSettings();
        long revision = before.path("revision").asLong();
        ObjectNode settingsPayload = editablePayload(before);
        settingsPayload.put("logo", mediaUrl);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch mediaLocked = new CountDownLatch(1);
        CountDownLatch deleteStarted = new CountDownLatch(1);
        try {
            Future<SiteSettings> settingsSave = pool.submit(() -> new TransactionTemplate(transactionManager)
                    .execute(status -> {
                        lockMediaRow(mediaId);
                        mediaLocked.countDown();
                        awaitLatch(deleteStarted, "delete request started");
                        sleepQuietly(300);
                        return settingsService.save(settingsPayload);
                    }));
            assertTrue(mediaLocked.await(10, TimeUnit.SECONDS), "holder locked media row");

            Future<ResponseEntity<JsonNode>> deleteRequest = pool.submit(() -> {
                deleteStarted.countDown();
                return deleteJson(ADMIN_MEDIA + "/" + mediaId, adminToken);
            });

            SiteSettings saved = settingsSave.get(30, TimeUnit.SECONDS);
            assertEquals(revision + 1, saved.revision(), "settings save committed");
            assertEquals(mediaUrl, saved.logo());

            ResponseEntity<JsonNode> deleteResponse = deleteRequest.get(30, TimeUnit.SECONDS);
            assertError(deleteResponse, 409, "MEDIA_IN_USE");
            assertEquals(1, mediaRowCount(mediaId), "media row still present");
            assertEquals(200, getMediaBytes(mediaUrl).getStatusCode().value(), "media still public");
            assertEquals(mediaUrl, currentSettings().path("logo").asText(), "reference persisted");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void mediaDeleteHoldingLockWinsAndSettingsSaveIsRejectedWithoutDanglingReference() throws Exception {
        ResponseEntity<JsonNode> uploaded = uploadPng(uniqueName("race-delete-win.png"), 2, 2);
        assertEquals(201, uploaded.getStatusCode().value());
        String mediaId = uploaded.getBody().path("id").asText();
        String mediaUrl = uploaded.getBody().path("url").asText();
        String mediaKey = keyFromUrl(mediaUrl);

        JsonNode before = currentSettings();
        long revision = before.path("revision").asLong();
        ObjectNode settingsPayload = editablePayload(before);
        settingsPayload.put("logo", mediaUrl);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch mediaLocked = new CountDownLatch(1);
        CountDownLatch saveStarted = new CountDownLatch(1);
        try {
            Future<Void> deleteWinner = pool.submit(() -> new TransactionTemplate(transactionManager)
                    .execute(status -> {
                        lockMediaRow(mediaId);
                        mediaLocked.countDown();
                        awaitLatch(saveStarted, "settings save started");
                        sleepQuietly(300);
                        mediaService.delete(mediaId);
                        return null;
                    }));
            assertTrue(mediaLocked.await(10, TimeUnit.SECONDS), "delete transaction locked media row");

            Future<ResponseEntity<JsonNode>> settingsRequest = pool.submit(() -> {
                saveStarted.countDown();
                return putSettings(settingsPayload, adminToken);
            });

            deleteWinner.get(30, TimeUnit.SECONDS);
            ResponseEntity<JsonNode> saveResponse = settingsRequest.get(30, TimeUnit.SECONDS);
            assertError(saveResponse, 400, "VALIDATION_ERROR");

            assertEquals(0, mediaRowCount(mediaId), "media metadata deleted");
            assertEquals(404, getJson(PUBLIC_MEDIA + "/" + mediaKey, null).getStatusCode().value());
            assertNull(storageService.get(mediaKey), "stored object cleaned after commit");
            JsonNode after = currentSettings();
            assertEquals(revision, after.path("revision").asLong(), "rejected save did not change revision");
            assertEquals("", after.path("logo").asText(), "no dangling settings reference");
            assertEquals(0, cleanupTaskCount(mediaKey), "cleanup task cleared after success");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void articleCreateReferencingConcurrentlyDeletedMediaIsRejected() throws Exception {
        ResponseEntity<JsonNode> uploaded = uploadPng(uniqueName("race-article-create.png"), 2, 2);
        assertEquals(201, uploaded.getStatusCode().value());
        String mediaId = uploaded.getBody().path("id").asText();
        String mediaUrl = uploaded.getBody().path("url").asText();
        String articleSlug = slug("race-delete-win");
        String category = term("并发删除分类");
        List<String> tags = List.of(term("并发删除标签"));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch mediaLocked = new CountDownLatch(1);
        CountDownLatch articleStarted = new CountDownLatch(1);
        try {
            Future<Void> deleteWinner = pool.submit(() -> new TransactionTemplate(transactionManager)
                    .execute(status -> {
                        lockMediaRow(mediaId);
                        mediaLocked.countDown();
                        awaitLatch(articleStarted, "article create started");
                        sleepQuietly(300);
                        mediaService.delete(mediaId);
                        return null;
                    }));
            assertTrue(mediaLocked.await(10, TimeUnit.SECONDS), "delete transaction locked media row");

            Future<ResponseEntity<JsonNode>> articleRequest = pool.submit(() -> {
                articleStarted.countDown();
                return postJson(ADMIN_ARTICLES, articlePayload(articleSlug, "并发文章",
                        "![图](" + mediaUrl + ")", null, category, tags, "DRAFT"), adminToken);
            });

            deleteWinner.get(30, TimeUnit.SECONDS);
            ResponseEntity<JsonNode> articleResponse = articleRequest.get(30, TimeUnit.SECONDS);
            assertError(articleResponse, 400, "VALIDATION_ERROR");
            assertEquals(0, jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM article WHERE slug = ?", Integer.class, articleSlug),
                    "article was not written");
            assertEquals(0, mediaRowCount(mediaId), "media metadata deleted");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void articleCreateHoldingMediaLockWinsAndDeleteIsRejected() throws Exception {
        ResponseEntity<JsonNode> uploaded = uploadPng(uniqueName("race-article-win.png"), 2, 2);
        assertEquals(201, uploaded.getStatusCode().value());
        String mediaId = uploaded.getBody().path("id").asText();
        String mediaUrl = uploaded.getBody().path("url").asText();
        String articleSlug = slug("race-article-win");
        String category = term("并发赢家分类");
        List<String> tags = List.of(term("并发赢家标签"));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch mediaLocked = new CountDownLatch(1);
        CountDownLatch deleteStarted = new CountDownLatch(1);
        try {
            Future<AdminArticleDetail> articleWriter = pool.submit(() -> new TransactionTemplate(transactionManager)
                    .execute(status -> {
                        lockMediaRow(mediaId);
                        mediaLocked.countDown();
                        awaitLatch(deleteStarted, "delete request started");
                        sleepQuietly(300);
                        return adminArticleService.create(new ArticleEditRequest(
                                "并发文章赢家", articleSlug, "![图](" + mediaUrl + ")", null,
                                category, tags, "DRAFT"));
                    }));
            assertTrue(mediaLocked.await(10, TimeUnit.SECONDS), "article transaction locked media row");

            Future<ResponseEntity<JsonNode>> deleteRequest = pool.submit(() -> {
                deleteStarted.countDown();
                return deleteJson(ADMIN_MEDIA + "/" + mediaId, adminToken);
            });

            AdminArticleDetail detail = articleWriter.get(30, TimeUnit.SECONDS);
            assertNotNull(detail.id(), "article created inside holder transaction");
            ResponseEntity<JsonNode> deleteResponse = deleteRequest.get(30, TimeUnit.SECONDS);
            assertError(deleteResponse, 409, "MEDIA_IN_USE");
            assertEquals(1, jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM article WHERE slug = ?", Integer.class, articleSlug),
                    "article referencing media exists");
            assertEquals(1, mediaRowCount(mediaId), "media row protected");

            // Removing the reference through the update path releases the media again.
            ResponseEntity<JsonNode> updated = putJson(ADMIN_ARTICLES + "/" + detail.id(),
                    articlePayload(articleSlug, "并发文章赢家", "无引用正文", null, category, tags, "DRAFT"),
                    adminToken);
            assertEquals(200, updated.getStatusCode().value(), "update removes reference");
            assertEquals(204, deleteJson(ADMIN_MEDIA + "/" + mediaId, adminToken).getStatusCode().value());
            assertEquals(404, getJson(PUBLIC_MEDIA + "/" + keyFromUrl(mediaUrl), null).getStatusCode().value());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void articleUpdateReferencingConcurrentlyDeletedMediaIsRejected() throws Exception {
        ResponseEntity<JsonNode> uploaded = uploadPng(uniqueName("race-article-update.png"), 2, 2);
        assertEquals(201, uploaded.getStatusCode().value());
        String mediaId = uploaded.getBody().path("id").asText();
        String mediaUrl = uploaded.getBody().path("url").asText();
        String articleSlug = slug("race-update");
        String category = term("并发更新分类");
        List<String> tags = List.of(term("并发更新标签"));
        JsonNode created = createArticleOk(articleSlug, "更新前", "原始正文", null, category, tags, "DRAFT");
        String articleId = created.path("id").asText();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch mediaLocked = new CountDownLatch(1);
        CountDownLatch updateStarted = new CountDownLatch(1);
        try {
            Future<Void> deleteWinner = pool.submit(() -> new TransactionTemplate(transactionManager)
                    .execute(status -> {
                        lockMediaRow(mediaId);
                        mediaLocked.countDown();
                        awaitLatch(updateStarted, "article update started");
                        sleepQuietly(300);
                        mediaService.delete(mediaId);
                        return null;
                    }));
            assertTrue(mediaLocked.await(10, TimeUnit.SECONDS), "delete transaction locked media row");

            Future<ResponseEntity<JsonNode>> updateRequest = pool.submit(() -> {
                updateStarted.countDown();
                return putJson(ADMIN_ARTICLES + "/" + articleId,
                        articlePayload(articleSlug, "更新后", "![图](" + mediaUrl + ")", null,
                                category, tags, "DRAFT"), adminToken);
            });

            deleteWinner.get(30, TimeUnit.SECONDS);
            ResponseEntity<JsonNode> updateResponse = updateRequest.get(30, TimeUnit.SECONDS);
            assertError(updateResponse, 400, "VALIDATION_ERROR");
            assertEquals("原始正文", jdbcTemplate.queryForObject(
                    "SELECT markdown FROM article WHERE id = ?", String.class, Long.valueOf(articleId)),
                    "article update rolled back");
            assertEquals(0, mediaRowCount(mediaId), "media metadata deleted");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void rolledBackDeleteTransactionKeepsMetadataFileAndCleanupTask() {
        ResponseEntity<JsonNode> uploaded = uploadPng(uniqueName("rollback-delete.png"), 2, 2);
        assertEquals(201, uploaded.getStatusCode().value());
        String mediaId = uploaded.getBody().path("id").asText();
        String mediaUrl = uploaded.getBody().path("url").asText();
        String mediaKey = keyFromUrl(mediaUrl);

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> {
            mediaService.delete(mediaId);
            assertEquals(0, mediaRowCount(mediaId), "metadata delete visible inside transaction");
            assertEquals(1, cleanupTaskCount(mediaKey), "cleanup outbox row written inside transaction");
            status.setRollbackOnly();
        });

        assertEquals(1, mediaRowCount(mediaId), "rolled back metadata row restored");
        assertEquals(0, cleanupTaskCount(mediaKey), "cleanup outbox row rolled back");
        assertNotNull(storageService.get(mediaKey), "stored file must not be lost on rollback");
        assertEquals(200, getMediaBytes(mediaUrl).getStatusCode().value(), "media still public after rollback");

        // A later real delete still removes metadata and file.
        assertEquals(204, deleteJson(ADMIN_MEDIA + "/" + mediaId, adminToken).getStatusCode().value());
        assertEquals(0, mediaRowCount(mediaId));
        assertNull(storageService.get(mediaKey), "file removed after committed delete");
        assertEquals(0, cleanupTaskCount(mediaKey), "cleanup task cleared after committed delete");
    }

    @Test
    void concurrentSettingsSaveAndDeleteRaceNeverLeavesDanglingReferences() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int iteration = 0; iteration < 12; iteration++) {
                ResponseEntity<JsonNode> uploaded = uploadPng(uniqueName("race-loop-" + iteration + ".png"), 1, 1);
                assertEquals(201, uploaded.getStatusCode().value(), "upload iteration " + iteration);
                String mediaId = uploaded.getBody().path("id").asText();
                String mediaUrl = uploaded.getBody().path("url").asText();

                JsonNode before = currentSettings();
                ObjectNode payload = editablePayload(before);
                payload.put("logo", mediaUrl);

                CyclicBarrier barrier = new CyclicBarrier(2);
                Future<ResponseEntity<JsonNode>> settingsFuture = pool.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return putSettings(payload, adminToken);
                });
                Future<ResponseEntity<JsonNode>> deleteFuture = pool.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return deleteJson(ADMIN_MEDIA + "/" + mediaId, adminToken);
                });
                ResponseEntity<JsonNode> settingsResponse = settingsFuture.get(30, TimeUnit.SECONDS);
                ResponseEntity<JsonNode> deleteResponse = deleteFuture.get(30, TimeUnit.SECONDS);
                int settingsStatus = settingsResponse.getStatusCode().value();
                int deleteStatus = deleteResponse.getStatusCode().value();

                if (deleteStatus == 204) {
                    assertEquals(400, settingsStatus,
                            "delete winning must reject the settings save (iteration " + iteration + ")");
                    assertEquals("VALIDATION_ERROR", settingsResponse.getBody().path("code").asText());
                    assertEquals(0, mediaRowCount(mediaId), "deleted metadata (iteration " + iteration + ")");
                    assertEquals(404, getJson(PUBLIC_MEDIA + "/" + keyFromUrl(mediaUrl), null)
                            .getStatusCode().value(), "deleted media is not public");
                    assertNotEquals(mediaUrl, currentSettings().path("logo").asText(),
                            "no dangling reference after delete won (iteration " + iteration + ")");
                } else if (deleteStatus == 409) {
                    assertEquals(200, settingsStatus,
                            "delete rejected means settings reference committed (iteration " + iteration + ")");
                    assertEquals("MEDIA_IN_USE", deleteResponse.getBody().path("code").asText());
                    assertEquals(1, mediaRowCount(mediaId), "media kept while referenced");
                    assertEquals(200, getMediaBytes(mediaUrl).getStatusCode().value());
                    assertEquals(mediaUrl, currentSettings().path("logo").asText());
                } else {
                    throw new AssertionError("unexpected delete status " + deleteStatus
                            + " iteration " + iteration);
                }
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private void lockMediaRow(String mediaId) {
        Long lockedId = jdbcTemplate.queryForObject(
                "SELECT id FROM media WHERE id = ? FOR UPDATE", Long.class, Long.valueOf(mediaId));
        assertNotNull(lockedId, "media row locked");
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while coordinating lock race", ex);
        }
    }

    private static void awaitLatch(CountDownLatch latch, String what) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting for " + what);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted waiting for " + what, ex);
        }
    }

    private int mediaRowCount(String mediaId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM media WHERE id = ?", Integer.class, Long.valueOf(mediaId));
        return count == null ? 0 : count;
    }

    private int cleanupTaskCount(String storageKey) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM media_cleanup_task WHERE storage_key = ?", Integer.class, storageKey);
        return count == null ? 0 : count;
    }
}
