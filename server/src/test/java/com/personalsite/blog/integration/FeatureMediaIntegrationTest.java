package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.support.LocalTestEnvironment;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Media reference protection for the T08B feature modules: every referenced media (moment image,
 * music cover, game cover, album cover, photo image, project cover, profile avatar) blocks
 * deletion with 409 MEDIA_IN_USE; removing the reference allows deletion; missing media keys on
 * writes are rejected without persisting; concurrent delete vs write never leaves dangling refs.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.auth.rate-limit.max-attempts=1000",
                "app.auth.rate-limit.window=PT1M"
        })
@ContextConfiguration(initializers = LocalTestEnvironment.Initializer.class)
class FeatureMediaIntegrationTest extends FeatureIntegrationSupport {

    private void assertDeleteInUse(String mediaId) {
        assertError(deleteJson(ADMIN_MEDIA + "/" + mediaId, adminToken), 409, "MEDIA_IN_USE");
        assertEquals(200, getMediaBytes("/api/v1/media/" + mediaKeyById(mediaId)).getStatusCode().value());
    }

    private String mediaKeyById(String mediaId) {
        return jdbcTemplate.queryForObject("SELECT storage_key FROM media WHERE id = ?", String.class, Long.valueOf(mediaId));
    }

    private String[] upload(String filename, int width, int height) {
        ResponseEntity<JsonNode> response = uploadPng(uniqueName(filename), width, height);
        assertEquals(201, response.getStatusCode().value());
        JsonNode body = response.getBody();
        return new String[]{body.path("id").asText(), body.path("url").asText()};
    }

    @Test
    void everyModuleReferenceProtectsMediaAndReleasingAllowsDeletion() {
        // moment image
        String[] momentMedia = upload("ref-moment.png", 2, 2);
        JsonNode moment = createOk(ADMIN_MOMENTS, momentPayload(title("ref-m"), List.of(momentMedia[1]), 0, false));
        assertDeleteInUse(momentMedia[0]);
        updateOk(ADMIN_MOMENTS, moment.path("id").asText(), momentPayload(title("ref-m"), List.of(), 0, false));
        deleteOk(ADMIN_MEDIA, momentMedia[0]);

        // music cover
        String[] musicMedia = upload("ref-music.png", 2, 2);
        JsonNode music = createOk(ADMIN_MUSIC, musicPayload(title("ref-music"), "a", "", musicMedia[1],
                "https://example.com/a.mp3", "", 0, false));
        assertDeleteInUse(musicMedia[0]);
        deleteOk(ADMIN_MUSIC, music.path("id").asText());
        deleteOk(ADMIN_MEDIA, musicMedia[0]);

        // game cover
        String[] gameMedia = upload("ref-game.png", 2, 2);
        JsonNode game = createOk(ADMIN_GAMES, gamePayload(title("ref-game"), gameMedia[1], "", "PLAYING", null, 0, "", null, 0, false));
        assertDeleteInUse(gameMedia[0]);
        updateOk(ADMIN_GAMES, game.path("id").asText(), gamePayload(title("ref-game"), "", "", "PLAYING", null, 0, "", null, 0, false));
        deleteOk(ADMIN_MEDIA, gameMedia[0]);

        // album cover + photo image (photo row also blocks its media)
        String[] albumMedia = upload("ref-album.png", 2, 2);
        String[] photoMedia = upload("ref-photo.png", 5, 4);
        JsonNode album = createOk(ADMIN_ALBUMS, albumPayload(title("ref-album"), "", albumMedia[1], 0, true));
        JsonNode photo = createOk(ADMIN_PHOTOS, photoPayload(album.path("id").asText(), photoMedia[1], "", 0, true));
        assertDeleteInUse(albumMedia[0]);
        assertDeleteInUse(photoMedia[0]);
        // Deleting the album while photos exist is 409; deleting the photo unlocks its media.
        assertError(deleteJson(ADMIN_ALBUMS + "/" + album.path("id").asText(), adminToken), 409, "RESOURCE_IN_USE");
        deleteOk(ADMIN_PHOTOS, photo.path("id").asText());
        deleteOk(ADMIN_MEDIA, photoMedia[0]);
        deleteOk(ADMIN_ALBUMS, album.path("id").asText());
        deleteOk(ADMIN_MEDIA, albumMedia[0]);

        // project cover
        String[] projectMedia = upload("ref-project.png", 2, 2);
        JsonNode project = createOk(ADMIN_PROJECTS, projectPayload(title("ref-project"), projectMedia[1], "",
                List.of("Java"), "", "", "ACTIVE", 0, false));
        assertDeleteInUse(projectMedia[0]);
        deleteOk(ADMIN_PROJECTS, project.path("id").asText());
        deleteOk(ADMIN_MEDIA, projectMedia[0]);

        // profile avatar
        String[] profileMedia = upload("ref-profile.png", 2, 2);
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("intro", "");
        profile.put("avatar", profileMedia[1]);
        profile.put("socials", List.of());
        profile.put("techStack", List.of());
        ResponseEntity<JsonNode> saved = putJson(ADMIN_PROFILE, profile, adminToken);
        assertEquals(200, saved.getStatusCode().value());
        assertDeleteInUse(profileMedia[0]);
        profile.put("avatar", "");
        assertEquals(200, putJson(ADMIN_PROFILE, profile, adminToken).getStatusCode().value());
        deleteOk(ADMIN_MEDIA, profileMedia[0]);
    }

    @Test
    void writesReferencingMissingOrForeignMediaAreRejectedWithoutPersisting() {
        String missingUrl = "/api/v1/media/ffffffffffffffffffffffffffffffff";
        String externalUrl = "https://example.com/not-local.png";
        // moment image list with missing key
        assertError(postJson(ADMIN_MOMENTS, momentPayload(title("bad-media-m"), List.of(missingUrl), 0, false), adminToken),
                400, "VALIDATION_ERROR");
        assertError(postJson(ADMIN_MOMENTS, momentPayload(title("bad-media-m2"), List.of(externalUrl), 0, false), adminToken),
                400, "VALIDATION_ERROR");
        // music cover
        assertError(postJson(ADMIN_MUSIC, musicPayload(title("bad-media-music"), "a", "", missingUrl,
                "https://example.com/a.mp3", "", 0, false), adminToken), 400, "VALIDATION_ERROR");
        // game cover
        assertError(postJson(ADMIN_GAMES, gamePayload(title("bad-media-game"), missingUrl, "", "PLAYING", null, 0, "", null, 0, false), adminToken),
                400, "VALIDATION_ERROR");
        // album cover
        assertError(postJson(ADMIN_ALBUMS, albumPayload(title("bad-media-album"), "", missingUrl, 0, false), adminToken),
                400, "VALIDATION_ERROR");
        // project cover
        assertError(postJson(ADMIN_PROJECTS, projectPayload(title("bad-media-project"), missingUrl, "", List.of(), "", "", "ACTIVE", 0, false), adminToken),
                400, "VALIDATION_ERROR");
        // photo image missing key; valid album
        String albumId = createOk(ADMIN_ALBUMS, albumPayload(title("bad-media-album-ok"), "", "", 0, false)).path("id").asText();
        assertError(postJson(ADMIN_PHOTOS, photoPayload(albumId, missingUrl, "", 0, false), adminToken), 400, "VALIDATION_ERROR");
        // profile avatar missing key
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("intro", "");
        profile.put("avatar", missingUrl);
        profile.put("socials", List.of());
        profile.put("techStack", List.of());
        assertError(putJson(ADMIN_PROFILE, profile, adminToken), 400, "VALIDATION_ERROR");
        // update referencing missing media keeps the original row untouched
        String good = mediaUrl("good.png");
        JsonNode music = createOk(ADMIN_MUSIC, musicPayload(title("keep-music"), "a", "", good,
                "https://example.com/a.mp3", "", 0, false));
        assertError(putJson(ADMIN_MUSIC + "/" + music.path("id").asText(), musicPayload(title("changed"), "a", "", missingUrl,
                "https://example.com/a.mp3", "", 0, false), adminToken), 400, "VALIDATION_ERROR");
        JsonNode after = getJson(ADMIN_MUSIC + "/" + music.path("id").asText(), adminToken).getBody();
        assertEquals(title("keep-music"), after.path("title").asText(), "failed update leaves row untouched");
        assertEquals(good, after.path("cover").asText());
        // nothing persisted from rejected creates
        Long moments = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM moment WHERE text LIKE ?", Long.class, title("bad-media%"));
        assertEquals(0L, moments);
        Long games = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM game WHERE title LIKE ?", Long.class, title("bad-media%"));
        assertEquals(0L, games);
        Long albums = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM album WHERE title LIKE ?", Long.class, title("bad-media%"));
        assertEquals(1L, albums, "only the valid album persisted");
    }

    @Test
    void mediaDeleteRacingFeatureWriteNeverLeavesDanglingReference() throws Exception {
        for (int round = 0; round < 6; round++) {
            String[] media = upload("race-" + round + ".png", 2, 2);
            String mediaId = media[0];
            String audioUrl = "https://media.example.test/audio/race-" + round + ".mp3";
            Map<String, Object> payload = musicPayload(title("race-" + round), "a", "", media[1], audioUrl, "", 0, false);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            CountDownLatch start = new CountDownLatch(1);
            try {
                Future<ResponseEntity<JsonNode>> write = pool.submit(() -> {
                    start.await();
                    return postJson(ADMIN_MUSIC, payload, adminToken);
                });
                Future<ResponseEntity<JsonNode>> delete = pool.submit(() -> {
                    start.await();
                    return deleteJson(ADMIN_MEDIA + "/" + mediaId, adminToken);
                });
                start.countDown();
                ResponseEntity<JsonNode> writeResponse = write.get(30, TimeUnit.SECONDS);
                ResponseEntity<JsonNode> deleteResponse = delete.get(30, TimeUnit.SECONDS);
                int writeStatus = writeResponse.getStatusCode().value();
                int deleteStatus = deleteResponse.getStatusCode().value();
                if (writeStatus == 201) {
                    assertEquals(409, deleteStatus, "a committed reference blocks media delete");
                    assertEquals("MEDIA_IN_USE", deleteResponse.getBody().path("code").asText());
                    Long refs = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM music WHERE cover = ?", Long.class, media[1]);
                    assertEquals(1L, refs);
                } else {
                    assertEquals(400, writeStatus, "lost media race rejects the write");
                    assertEquals("VALIDATION_ERROR", writeResponse.getBody().path("code").asText());
                    assertEquals(204, deleteStatus, "unreferenced media delete succeeds");
                    Long refs = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM music WHERE cover = ?", Long.class, media[1]);
                    assertEquals(0L, refs, "no dangling reference persisted");
                }
            } finally {
                pool.shutdownNow();
            }
        }
    }
}
