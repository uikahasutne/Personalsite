package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalsite.blog.media.service.MediaService;
import com.personalsite.blog.profile.service.ProfileService;
import com.personalsite.blog.support.LocalTestEnvironment;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Media reference protection for the profile Markdown intro (review follow-up): local media
 * URLs embedded in {@code intro} are parsed with the same MediaUrls parser used by articles,
 * protected against deletion, rejected when the key does not exist, and serialized against
 * media deletion with the shared lock order (profile row first, then media rows by ascending id;
 * media delete locks its media row first and only plain-reads profile).
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.auth.rate-limit.max-attempts=1000",
                "app.auth.rate-limit.window=PT1M"
        })
@ContextConfiguration(initializers = LocalTestEnvironment.Initializer.class)
class FeatureProfileMediaIntegrationTest extends FeatureIntegrationSupport {

    private static final String MISSING_MEDIA_URL = "/api/v1/media/ffffffffffffffffffffffffffffffff";

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private MediaService mediaService;

    @Autowired
    private ProfileService profileService;

    @Autowired
    private ObjectMapper objectMapper;

    private Map<String, Object> profilePayload(String intro, String avatar) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("intro", intro);
        body.put("avatar", avatar);
        body.put("socials", List.of());
        body.put("techStack", List.of());
        return body;
    }

    private String[] upload(String filename, int width, int height) {
        ResponseEntity<JsonNode> response = uploadPng(uniqueName(filename), width, height);
        assertEquals(201, response.getStatusCode().value(), "media upload " + filename);
        JsonNode body = response.getBody();
        assertNotNull(body);
        return new String[]{body.path("id").asText(), body.path("url").asText()};
    }

    @Test
    void foldersPreserveLinksAndInlineImagesAndProfilePhotosBlockDeletion() {
        String[] image = upload("inline.png", 4, 4);
        String path = ADMIN_MEDIA + "/" + image[0];
        assertEquals(204, putJson(path + "/folder?folder=MOMENT", Map.of(), adminToken).getStatusCode().value());
        assertEquals(400, putJson(path + "/folder?folder=BAD", Map.of(), adminToken).getStatusCode().value());
        var rows = getJson(ADMIN_MEDIA + "?folder=MOMENT", adminToken).getBody().path("items");
        assertEquals(image[1], rows.get(0).path("url").asText());
        assertEquals("MOMENT", rows.get(0).path("folder").asText());
        var moment = createOk(ADMIN_MOMENTS, momentPayload(title("inline") + " ![](" + image[1] + ") end", List.of(), 0, false));
        assertError(deleteJson(path, adminToken), 409, "MEDIA_IN_USE");
        deleteOk(ADMIN_MOMENTS, moment.path("id").asText());
        var profile = profilePayload("", "");
        profile.put("photo", image[1]);
        assertEquals(image[1], putJson(ADMIN_PROFILE, profile, adminToken).getBody().path("photo").asText());
        assertError(deleteJson(path, adminToken), 409, "MEDIA_IN_USE");
        profile.put("photo", "");
        assertEquals(200, putJson(ADMIN_PROFILE, profile, adminToken).getStatusCode().value());
        deleteOk(ADMIN_MEDIA, image[0]);
    }

    private int mediaRowCount(String mediaId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM media WHERE id = ?", Integer.class, Long.valueOf(mediaId));
        return count == null ? 0 : count;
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

    @Test
    void introEmbeddedMediaIsProtectedAndReleasable() {
        String[] media = upload("intro-only.png", 2, 2);
        String mediaId = media[0];
        String mediaUrl = media[1];
        String intro = "## 关于我\n\n" + title("intro-body") + "\n\n![插图](" + mediaUrl + ")\n\n结尾文字";

        // Only the Markdown intro references the media; avatar stays empty.
        ResponseEntity<JsonNode> saved = putJson(ADMIN_PROFILE, profilePayload(intro, ""), adminToken);
        assertEquals(200, saved.getStatusCode().value(), "profile save with intro image: " + saved.getBody());
        assertEquals(intro, saved.getBody().path("intro").asText(), "Markdown stored verbatim");
        assertEquals("", saved.getBody().path("avatar").asText(), "avatar remains empty");
        assertEquals(intro, getJson(PUBLIC_PROFILE, null).getBody().path("intro").asText());

        // Deleting the embedded media is rejected with 409 MEDIA_IN_USE; metadata and payload stay.
        assertError(deleteJson(ADMIN_MEDIA + "/" + mediaId, adminToken), 409, "MEDIA_IN_USE");
        assertEquals(1, mediaRowCount(mediaId), "referenced media row kept");
        assertEquals(200, getMediaBytes(mediaUrl).getStatusCode().value(), "referenced media still public");

        // Removing the reference from intro allows deletion again.
        ResponseEntity<JsonNode> cleared = putJson(ADMIN_PROFILE, profilePayload("无图片简介 " + title("cleared"), ""), adminToken);
        assertEquals(200, cleared.getStatusCode().value(), "profile save without media");
        assertEquals("无图片简介 " + title("cleared"), cleared.getBody().path("intro").asText());
        deleteOk(ADMIN_MEDIA, mediaId);
        assertEquals(0, mediaRowCount(mediaId), "media row deleted after reference removed");
        assertEquals(404, getMediaBytes(mediaUrl).getStatusCode().value(), "released media no longer public");
        assertEquals("无图片简介 " + title("cleared"), getJson(PUBLIC_PROFILE, null).getBody().path("intro").asText());
    }

    @Test
    void introReferencingMissingLocalMediaKeyIsRejectedWithoutPersisting() {
        String[] good = upload("intro-mixed.png", 2, 2);
        String goodUrl = good[1];
        String originalIntro = "原简介 " + title("keep-intro");
        ResponseEntity<JsonNode> baseline = putJson(ADMIN_PROFILE, profilePayload(originalIntro, ""), adminToken);
        assertEquals(200, baseline.getStatusCode().value(), "baseline profile save");

        // A well-formed local media URL whose key does not exist in media is rejected.
        String missingIntro = "前文\n\n![缺失](" + MISSING_MEDIA_URL + ")\n\n后文";
        ResponseEntity<JsonNode> missing = putJson(ADMIN_PROFILE, profilePayload(missingIntro, ""), adminToken);
        assertError(missing, 400, "VALIDATION_ERROR");
        assertEquals(originalIntro, getJson(PUBLIC_PROFILE, null).getBody().path("intro").asText(),
                "rejected save leaves profile untouched");
        assertEquals(originalIntro, getJson(ADMIN_PROFILE, adminToken).getBody().path("intro").asText());

        // Mixed valid + missing keys are rejected as a whole; nothing is persisted or locked forever.
        String mixedIntro = "![合法](" + goodUrl + ")\n\n![缺失](" + MISSING_MEDIA_URL + ")";
        assertError(putJson(ADMIN_PROFILE, profilePayload(mixedIntro, ""), adminToken), 400, "VALIDATION_ERROR");
        assertEquals(originalIntro, getJson(PUBLIC_PROFILE, null).getBody().path("intro").asText());
        // The valid media in the rejected payload was never referenced: deletion succeeds (204).
        deleteOk(ADMIN_MEDIA, good[0]);
        assertEquals(0, mediaRowCount(good[0]), "media from rejected payload was not referenced");
    }

    @Test
    void profileSaveHoldingMediaLockWinsAndMediaDeleteIsRejected() throws Exception {
        String[] media = upload("race-profile-win.png", 2, 2);
        String mediaId = media[0];
        String mediaUrl = media[1];
        String intro = "![图](" + mediaUrl + ")";
        JsonNode payload = objectMapper.valueToTree(profilePayload(intro, ""));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch mediaLocked = new CountDownLatch(1);
        CountDownLatch deleteStarted = new CountDownLatch(1);
        try {
            Future<Object> profileWriter = pool.submit(() -> new TransactionTemplate(transactionManager)
                    .execute(status -> {
                        // Simulates a profile save that already acquired the media row lock in the
                        // shared order (profile row, then media rows by ascending id).
                        lockMediaRow(mediaId);
                        mediaLocked.countDown();
                        awaitLatch(deleteStarted, "delete request started");
                        sleepQuietly(300);
                        return profileService.save(payload);
                    }));
            assertTrue(mediaLocked.await(10, TimeUnit.SECONDS), "profile transaction locked media row");

            Future<ResponseEntity<JsonNode>> deleteRequest = pool.submit(() -> {
                deleteStarted.countDown();
                return deleteJson(ADMIN_MEDIA + "/" + mediaId, adminToken);
            });

            profileWriter.get(30, TimeUnit.SECONDS);
            ResponseEntity<JsonNode> deleteResponse = deleteRequest.get(30, TimeUnit.SECONDS);
            assertError(deleteResponse, 409, "MEDIA_IN_USE");
            assertEquals(1, mediaRowCount(mediaId), "media row protected while intro references it");
            assertEquals(200, getMediaBytes(mediaUrl).getStatusCode().value(), "media still public");
            assertEquals(intro, getJson(PUBLIC_PROFILE, null).getBody().path("intro").asText(), "intro reference persisted");

            // Release through the API and delete afterwards.
            assertEquals(200, putJson(ADMIN_PROFILE, profilePayload("", ""), adminToken).getStatusCode().value());
            deleteOk(ADMIN_MEDIA, mediaId);
            assertEquals(404, getMediaBytes(mediaUrl).getStatusCode().value());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void mediaDeleteHoldingLockWinsAndProfileSaveIsRejectedWithoutDanglingReference() throws Exception {
        String[] media = upload("race-delete-win.png", 2, 2);
        String mediaId = media[0];
        String mediaUrl = media[1];
        String mediaKey = keyFromUrl(mediaUrl);
        JsonNode beforeProfile = getJson(PUBLIC_PROFILE, null).getBody();
        assertNotNull(beforeProfile);
        Map<String, Object> payload = profilePayload("![图](" + mediaUrl + ")", "");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch mediaLocked = new CountDownLatch(1);
        CountDownLatch saveStarted = new CountDownLatch(1);
        try {
            Future<Void> deleteWinner = pool.submit(() -> new TransactionTemplate(transactionManager)
                    .execute(status -> {
                        // Media deletion locks its target media row first, then plain-reads profile.
                        lockMediaRow(mediaId);
                        mediaLocked.countDown();
                        awaitLatch(saveStarted, "profile save started");
                        sleepQuietly(300);
                        mediaService.delete(mediaId);
                        return null;
                    }));
            assertTrue(mediaLocked.await(10, TimeUnit.SECONDS), "delete transaction locked media row");

            Future<ResponseEntity<JsonNode>> profileRequest = pool.submit(() -> {
                saveStarted.countDown();
                return putJson(ADMIN_PROFILE, payload, adminToken);
            });

            deleteWinner.get(30, TimeUnit.SECONDS);
            ResponseEntity<JsonNode> profileResponse = profileRequest.get(30, TimeUnit.SECONDS);
            assertError(profileResponse, 400, "VALIDATION_ERROR");

            assertEquals(0, mediaRowCount(mediaId), "media metadata deleted");
            assertEquals(404, getMediaBytes(mediaUrl).getStatusCode().value(), "deleted media not public");
            assertEquals(404, getJson(PUBLIC_MEDIA + "/" + mediaKey, null).getStatusCode().value());
            JsonNode afterProfile = getJson(PUBLIC_PROFILE, null).getBody();
            assertEquals(beforeProfile, afterProfile, "rejected profile save left profile unchanged");
            assertFalse(afterProfile.path("intro").asText().contains(mediaUrl), "no dangling intro reference");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void profileSaveRacingMediaDeleteNeverLeavesDanglingReference() throws Exception {
        for (int round = 0; round < 5; round++) {
            String[] media = upload("race-barrier-" + round + ".png", 2, 2);
            String mediaId = media[0];
            String mediaUrl = media[1];
            Map<String, Object> payload = profilePayload("## 简介 " + round + "\n\n![图](" + mediaUrl + ")", "");

            ExecutorService pool = Executors.newFixedThreadPool(2);
            CyclicBarrier barrier = new CyclicBarrier(2);
            try {
                Future<ResponseEntity<JsonNode>> profileFuture = pool.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return putJson(ADMIN_PROFILE, payload, adminToken);
                });
                Future<ResponseEntity<JsonNode>> deleteFuture = pool.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return deleteJson(ADMIN_MEDIA + "/" + mediaId, adminToken);
                });
                ResponseEntity<JsonNode> profileResponse = profileFuture.get(30, TimeUnit.SECONDS);
                ResponseEntity<JsonNode> deleteResponse = deleteFuture.get(30, TimeUnit.SECONDS);
                int profileStatus = profileResponse.getStatusCode().value();
                int deleteStatus = deleteResponse.getStatusCode().value();

                if (deleteStatus == 204) {
                    assertError(profileResponse, 400, "VALIDATION_ERROR");
                    assertEquals(0, mediaRowCount(mediaId), "deleted metadata (round " + round + ")");
                    assertEquals(404, getMediaBytes(mediaUrl).getStatusCode().value(), "deleted media not public");
                    assertFalse(getJson(PUBLIC_PROFILE, null).getBody().path("intro").asText().contains(mediaUrl),
                            "no dangling reference after delete won (round " + round + ")");
                } else if (deleteStatus == 409) {
                    assertEquals(200, profileStatus, "delete rejected means profile reference committed (round " + round + ")");
                    assertEquals("MEDIA_IN_USE", deleteResponse.getBody().path("code").asText());
                    assertEquals(1, mediaRowCount(mediaId), "media kept while referenced (round " + round + ")");
                    assertTrue(getJson(PUBLIC_PROFILE, null).getBody().path("intro").asText().contains(mediaUrl),
                            "profile intro reference persisted (round " + round + ")");
                } else {
                    throw new AssertionError("unexpected delete status " + deleteStatus + " round " + round);
                }
            } finally {
                pool.shutdownNow();
            }
        }
    }
}
