package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.support.LocalTestEnvironment;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.auth.rate-limit.max-attempts=1000",
                "app.auth.rate-limit.window=PT1M"
        })
@ContextConfiguration(initializers = LocalTestEnvironment.Initializer.class)
class FeaturePublicIntegrationTest extends FeatureIntegrationSupport {

    @Test
    void publicCollectionsExposeRealPagesAndProfileDefaults() {
        for (String path : List.of(PUBLIC_MOMENTS, PUBLIC_MUSIC, PUBLIC_GAMES, PUBLIC_ALBUMS, PUBLIC_PHOTOS, PUBLIC_PROJECTS)) {
            ResponseEntity<JsonNode> response = getJson(path + "?page=1&size=100", null);
            assertEquals(200, response.getStatusCode().value(), "public list status " + path);
            JsonNode page = response.getBody();
            assertNotNull(page);
            assertPageShape(page, 1, 100, page.path("total").asLong());
            for (JsonNode item : page.path("items")) {
                assertTrue(item.path("published").asBoolean(), "public list only exposes published items");
                assertTrue(item.path("id").isTextual() && item.path("id").asText().matches("\\d+"),
                        "id is a decimal string");
                assertTrue(item.path("sortOrder").isInt() && item.path("sortOrder").asInt() >= 0, "sortOrder");
                Instant.parse(item.path("createdAt").asText());
                Instant.parse(item.path("updatedAt").asText());
            }
        }
        ResponseEntity<JsonNode> profile = getJson(PUBLIC_PROFILE, null);
        assertEquals(200, profile.getStatusCode().value(), "profile status");
        JsonNode body = profile.getBody();
        assertNotNull(body);
        assertEquals(4, body.size(), "profile fields");
        assertTrue(body.path("intro").isTextual());
        assertTrue(body.path("avatar").isTextual());
        assertTrue(body.path("socials").isArray());
        assertTrue(body.path("techStack").isArray());
        assertEquals(body, getJson(ADMIN_PROFILE, adminToken).getBody(), "public and admin profile identical");
    }

    @Test
    void draftsAreHiddenFromPublicDetailListsAndAssociationQueries() {
        // moment (draft) + published moment
        JsonNode draftMoment = createOk(ADMIN_MOMENTS, momentPayload(title("mom-draft"), List.of(), 1, false));
        JsonNode pubMoment = createOk(ADMIN_MOMENTS, momentPayload(title("mom-pub"), List.of(), 2, true));
        assertTrue(draftMoment.path("publishedAt").isNull(), "draft moment has no publishedAt");
        assertNotNull(pubMoment.path("publishedAt").textValue(), "published moment has publishedAt");
        assertEquals(Set.of("id", "text", "channel", "images", "sortOrder", "published", "publishedAt", "createdAt", "updatedAt"),
                fieldNames(draftMoment), "moment shape");
        assertError(getJson(PUBLIC_MOMENTS + "/" + draftMoment.path("id").asText(), null), 404, "RESOURCE_NOT_FOUND");
        assertEquals(200, getJson(PUBLIC_MOMENTS + "/" + pubMoment.path("id").asText(), null).getStatusCode().value());
        assertEquals(200, getJson(ADMIN_MOMENTS + "/" + draftMoment.path("id").asText(), adminToken).getStatusCode().value());
        assertFalse(allPublicIds(PUBLIC_MOMENTS).contains(draftMoment.path("id").asText()), "draft moment hidden from public list");
        assertTrue(allPublicIds(PUBLIC_MOMENTS).contains(pubMoment.path("id").asText()));
        assertFalse(allIds(ADMIN_MOMENTS, adminToken).isEmpty());

        // music draft + published
        JsonNode draftMusic = createOk(ADMIN_MUSIC, musicPayload(title("music-draft"), "Artist", "", "",
                "https://cdn.example.com/a.mp3", "", 0, false));
        JsonNode pubMusic = createOk(ADMIN_MUSIC, musicPayload(title("music-pub"), "Artist", "Album", "",
                "", "https://example.com/song", 0, true));
        assertError(getJson(PUBLIC_MUSIC + "/" + draftMusic.path("id").asText(), null), 404, "RESOURCE_NOT_FOUND");
        assertEquals(200, getJson(PUBLIC_MUSIC + "/" + pubMusic.path("id").asText(), null).getStatusCode().value());
        assertEquals("", pubMusic.path("audioUrl").asText(), "external-only music keeps empty audioUrl");
        assertEquals("https://example.com/song", pubMusic.path("externalUrl").asText());
        assertFalse(allPublicIds(PUBLIC_MUSIC).contains(draftMusic.path("id").asText()));

        // game draft + published
        JsonNode draftGame = createOk(ADMIN_GAMES, gamePayload(title("game-draft"), "", "", "WISHLIST", null, 0, "", null, 0, false));
        JsonNode pubGame = createOk(ADMIN_GAMES, gamePayload(title("game-pub"), "", "", "PLAYING", 8.5, 12.5, "好玩", "1245620", 0, true));
        assertError(getJson(PUBLIC_GAMES + "/" + draftGame.path("id").asText(), null), 404, "RESOURCE_NOT_FOUND");
        assertEquals(200, getJson(PUBLIC_GAMES + "/" + pubGame.path("id").asText(), null).getStatusCode().value());
        assertTrue(pubGame.path("rating").isNumber() && pubGame.path("rating").asDouble() == 8.5, "rating one decimal");
        assertTrue(pubGame.path("rating").asText().equals("8.5"), "rating rendered with one decimal");
        assertEquals("1245620", pubGame.path("steamAppId").asText());
        assertTrue(draftGame.path("rating").isNull(), "null rating kept null");
        assertTrue(draftGame.path("steamAppId").isNull(), "null steamAppId kept null");
        assertEquals(0, draftGame.path("hours").asDouble(), "zero hours");
        assertFalse(allPublicIds(PUBLIC_GAMES).contains(draftGame.path("id").asText()));

        // album + photo association rules
        String image = mediaUrl("photo-public.png");
        JsonNode pubAlbum = createOk(ADMIN_ALBUMS, albumPayload(title("album-pub"), "", "", 0, true));
        JsonNode draftAlbum = createOk(ADMIN_ALBUMS, albumPayload(title("album-draft"), "", "", 0, false));
        String pubAlbumId = pubAlbum.path("id").asText();
        String draftAlbumId = draftAlbum.path("id").asText();

        JsonNode pubPhoto = createOk(ADMIN_PHOTOS, photoPayload(pubAlbumId, image, title("photo-pub"), 0, true));
        JsonNode draftPhotoInPubAlbum = createOk(ADMIN_PHOTOS, photoPayload(pubAlbumId, image, title("photo-draft"), 0, false));
        JsonNode pubPhotoInDraftAlbum = createOk(ADMIN_PHOTOS, photoPayload(draftAlbumId, image, title("photo-hidden-album"), 0, true));
        assertEquals(4, pubPhoto.path("width").asInt(), "width read from media");
        assertEquals(3, pubPhoto.path("height").asInt(), "height read from media");
        assertEquals(pubAlbumId, pubPhoto.path("albumId").asText());

        assertError(getJson(PUBLIC_ALBUMS + "/" + draftAlbumId, null), 404, "RESOURCE_NOT_FOUND");
        assertError(getJson(PUBLIC_PHOTOS + "/" + draftPhotoInPubAlbum.path("id").asText(), null), 404, "RESOURCE_NOT_FOUND");
        assertError(getJson(PUBLIC_PHOTOS + "/" + pubPhotoInDraftAlbum.path("id").asText(), null), 404, "RESOURCE_NOT_FOUND");
        assertEquals(200, getJson(PUBLIC_PHOTOS + "/" + pubPhoto.path("id").asText(), null).getStatusCode().value());
        List<String> visibleInPubAlbum = allPublicIds(PUBLIC_PHOTOS + "?albumId=" + pubAlbumId);
        assertTrue(visibleInPubAlbum.contains(pubPhoto.path("id").asText()));
        assertFalse(visibleInPubAlbum.contains(draftPhotoInPubAlbum.path("id").asText()), "draft photo hidden in published album");
        List<String> visibleInDraftAlbum = allPublicIds(PUBLIC_PHOTOS + "?albumId=" + draftAlbumId);
        assertFalse(visibleInDraftAlbum.contains(pubPhotoInDraftAlbum.path("id").asText()), "photo of unpublished album hidden");
        assertEquals(0, getJson(PUBLIC_PHOTOS + "?size=100&albumId=" + draftAlbumId, null).getBody().path("total").asLong());
        // Admin still sees every photo and the draft album.
        assertEquals(2, getJson(ADMIN_PHOTOS + "?size=100&albumId=" + pubAlbumId, adminToken).getBody().path("total").asLong());
        assertEquals(200, getJson(ADMIN_ALBUMS + "/" + draftAlbumId, adminToken).getStatusCode().value());
        assertError(getJson(PUBLIC_PHOTOS + "?albumId=abc", null), 400, "VALIDATION_ERROR");
        assertError(getJson(PUBLIC_PHOTOS + "?albumId=", null), 400, "VALIDATION_ERROR");
        // Unpublish the published photo: immediately hidden from public detail and filtered list.
        updateOk(ADMIN_PHOTOS, pubPhoto.path("id").asText(), photoPayload(pubAlbumId, image, title("photo-pub"), 0, false));
        assertError(getJson(PUBLIC_PHOTOS + "/" + pubPhoto.path("id").asText(), null), 404, "RESOURCE_NOT_FOUND");
        assertFalse(allPublicIds(PUBLIC_PHOTOS + "?albumId=" + pubAlbumId).contains(pubPhoto.path("id").asText()));
        // Album with photos (even unpublished photo) cannot be deleted while draftAlbum still has one.
        assertError(deleteJson(ADMIN_ALBUMS + "/" + draftAlbumId, adminToken), 409, "RESOURCE_IN_USE");

        // project draft + published
        JsonNode draftProject = createOk(ADMIN_PROJECTS, projectPayload(title("proj-draft"), "", "", List.of("Java"), "", "", "PLANNED", 0, false));
        JsonNode pubProject = createOk(ADMIN_PROJECTS, projectPayload(title("proj-pub"), "", "", List.of("Java", "Vue", "Java"), "https://github.com/example/repo", "", "ACTIVE", 0, true));
        assertEquals(2, pubProject.path("techStack").size(), "techStack deduplicated");
        assertEquals("Java", pubProject.path("techStack").get(0).asText());
        assertEquals("Vue", pubProject.path("techStack").get(1).asText());
        assertError(getJson(PUBLIC_PROJECTS + "/" + draftProject.path("id").asText(), null), 404, "RESOURCE_NOT_FOUND");
        assertEquals(200, getJson(PUBLIC_PROJECTS + "/" + pubProject.path("id").asText(), null).getStatusCode().value());
        assertFalse(allPublicIds(PUBLIC_PROJECTS).contains(draftProject.path("id").asText()));
    }

    @Test
    void sortingUsesSortOrderAscThenCreatedAtDescThenIdDescAndPaginationIsStable() {
        String prefix = title("sort-");
        JsonNode a = createOk(ADMIN_MOMENTS, momentPayload(prefix + "a", List.of(), 20, false));
        JsonNode b = createOk(ADMIN_MOMENTS, momentPayload(prefix + "b", List.of(), 10, false));
        JsonNode c = createOk(ADMIN_MOMENTS, momentPayload(prefix + "c", List.of(), 10, false));
        JsonNode d = createOk(ADMIN_MOMENTS, momentPayload(prefix + "d", List.of(), 10, false));
        // Same createdAt for b, c, d (id ascending b < c < d); a has a lower sortOrder any createdAt.
        LocalDateTime sameCreated = LocalDateTime.of(2099, 1, 1, 0, 0, 0);
        for (JsonNode node : List.of(b, c, d)) {
            jdbcTemplate.update("UPDATE moment SET created_at = ? WHERE id = ?", sameCreated, Long.valueOf(node.path("id").asText()));
        }
        jdbcTemplate.update("UPDATE moment SET created_at = ? WHERE id = ?", LocalDateTime.of(2098, 1, 1, 0, 0, 0),
                Long.valueOf(a.path("id").asText()));

        // Query only the rows of this test via a dedicated music collection? Moments have no
        // filter parameter, so use the admin list and compare the relative order of our ids.
        List<String> adminOrder = allIds(ADMIN_MOMENTS, adminToken);
        int idxB = adminOrder.indexOf(b.path("id").asText());
        int idxC = adminOrder.indexOf(c.path("id").asText());
        int idxD = adminOrder.indexOf(d.path("id").asText());
        int idxA = adminOrder.indexOf(a.path("id").asText());
        assertTrue(idxB >= 0 && idxC >= 0 && idxD >= 0 && idxA >= 0);
        assertTrue(idxD < idxC && idxC < idxB, "same sortOrder + createdAt: id desc tie-break");
        assertTrue(idxB < idxA, "lower sortOrder still comes first");
        assertTrue(idxD < idxA, "lower sortOrder first regardless of createdAt");

        // Music admin list: sortOrder asc, createdAt desc, id desc too.
        JsonNode m1 = createOk(ADMIN_MUSIC, musicPayload(prefix + "m1", "A", "", "", "https://example.com/1.mp3", "", 5, false));
        JsonNode m2 = createOk(ADMIN_MUSIC, musicPayload(prefix + "m2", "A", "", "", "https://example.com/1.mp3", "", 5, false));
        JsonNode m0 = createOk(ADMIN_MUSIC, musicPayload(prefix + "m0", "A", "", "", "https://example.com/1.mp3", "", 1, false));
        jdbcTemplate.update("UPDATE music SET created_at = ? WHERE id IN (?, ?)", LocalDateTime.of(2099, 2, 2, 0, 0, 0),
                Long.valueOf(m1.path("id").asText()), Long.valueOf(m2.path("id").asText()));
        List<String> musicOrder = allIds(ADMIN_MUSIC, adminToken);
        int i0 = musicOrder.indexOf(m0.path("id").asText());
        int i1 = musicOrder.indexOf(m1.path("id").asText());
        int i2 = musicOrder.indexOf(m2.path("id").asText());
        assertTrue(i0 < i2 && i2 < i1, "music: sortOrder asc then id desc");

        // Public timeline order: publishedAt desc, id desc.
        JsonNode p1 = createOk(ADMIN_MOMENTS, momentPayload(prefix + "p1", List.of(), 0, true));
        JsonNode p2 = createOk(ADMIN_MOMENTS, momentPayload(prefix + "p2", List.of(), 0, true));
        JsonNode p3 = createOk(ADMIN_MOMENTS, momentPayload(prefix + "p3", List.of(), 0, true));
        jdbcTemplate.update("UPDATE moment SET published_at = ? WHERE id IN (?, ?)", LocalDateTime.of(2099, 3, 3, 0, 0, 0),
                Long.valueOf(p1.path("id").asText()), Long.valueOf(p2.path("id").asText()));
        jdbcTemplate.update("UPDATE moment SET published_at = ? WHERE id = ?", LocalDateTime.of(2099, 4, 4, 0, 0, 0),
                Long.valueOf(p3.path("id").asText()));
        List<String> publicOrder = allIds(PUBLIC_MOMENTS, null);
        int o3 = publicOrder.indexOf(p3.path("id").asText());
        int o2 = publicOrder.indexOf(p2.path("id").asText());
        int o1 = publicOrder.indexOf(p1.path("id").asText());
        assertTrue(o3 < o2 && o2 < o1, "public timeline: publishedAt desc, id desc tie-break");
        // Drafts never appear in public timeline.
        assertFalse(publicOrder.contains(a.path("id").asText()));
        Instant prev = null;
        for (String id : publicOrder) {
            JsonNode detail = getJson(PUBLIC_MOMENTS + "/" + id, null).getBody();
            Instant publishedAt = Instant.parse(detail.path("publishedAt").asText());
            if (prev != null) {
                assertFalse(publishedAt.isAfter(prev), "public timeline ordered by publishedAt desc");
            }
            prev = publishedAt;
        }

        // Pagination: page concatenation equals the full ordering without duplicates or gaps.
        adminOrder = allIds(ADMIN_MOMENTS, adminToken);
        long total = getJson(ADMIN_MOMENTS + "?page=1&size=1", adminToken).getBody().path("total").asLong();
        List<String> collected = new ArrayList<>();
        int page = 1;
        while (collected.size() < total) {
            JsonNode p = getJson(ADMIN_MOMENTS + "?page=" + page + "&size=3", adminToken).getBody();
            assertPageShape(p, page, 3, total);
            for (JsonNode item : p.path("items")) {
                collected.add(item.path("id").asText());
            }
            if (p.path("items").size() == 0) {
                break;
            }
            page++;
        }
        assertEquals(total, collected.size(), "pages cover every row exactly once");
        assertEquals(adminOrder, collected, "page concatenation equals full ordering");
        // Page beyond the end is an empty page with real total.
        JsonNode beyond = getJson(ADMIN_MOMENTS + "?page=9999&size=3", adminToken).getBody();
        assertPageShape(beyond, 9999, 3, total);
        assertEquals(0, beyond.path("items").size());
        assertError(getJson(PUBLIC_MOMENTS + "?page=0", null), 400, "VALIDATION_ERROR");
        assertError(getJson(PUBLIC_MOMENTS + "?size=101", null), 400, "VALIDATION_ERROR");
        assertError(getJson(PUBLIC_MOMENTS + "?foo=1", null), 400, "VALIDATION_ERROR");
        assertError(getJson(ADMIN_MOMENTS + "?size=0", adminToken), 400, "VALIDATION_ERROR");
        assertError(getJson(PUBLIC_MOMENTS + "?size=1&size=2", null), 400, "VALIDATION_ERROR");
    }

    @Test
    void momentPublishedAtIsServerMaintainedAndKeepsFirstPublishTime() {
        JsonNode created = createOk(ADMIN_MOMENTS, momentPayload(title("published-at"), List.of(), 0, false));
        String id = created.path("id").asText();
        assertTrue(created.path("publishedAt").isNull());
        // publishedAt cannot be supplied by a client (unknown write field).
        Map<String, Object> withPublishedAt = momentPayload(title("bad"), List.of(), null, true);
        withPublishedAt.put("publishedAt", "2020-01-01T00:00:00Z");
        assertError(postJson(ADMIN_MOMENTS, withPublishedAt, adminToken), 400, "VALIDATION_ERROR");

        JsonNode published = updateOk(ADMIN_MOMENTS, id, momentPayload(title("published-at"), List.of(), 0, true));
        assertNotNull(published.path("publishedAt").textValue());
        // Simulate an older first-publish time, then update while still published: kept.
        LocalDateTime old = LocalDateTime.of(2024, 5, 6, 7, 8, 9, 123_000_000);
        jdbcTemplate.update("UPDATE moment SET published_at = ? WHERE id = ?", old, Long.valueOf(id));
        JsonNode updated = updateOk(ADMIN_MOMENTS, id, momentPayload(title("published-at-edited"), List.of(), 0, true));
        assertEquals("2024-05-06T07:08:09.123Z", updated.path("publishedAt").asText(), "first publish time kept");
        // Withdraw: public invisible, first publish time retained; republish keeps it.
        JsonNode withdrawn = updateOk(ADMIN_MOMENTS, id, momentPayload(title("published-at-edited"), List.of(), 0, false));
        assertEquals("2024-05-06T07:08:09.123Z", withdrawn.path("publishedAt").asText());
        assertError(getJson(PUBLIC_MOMENTS + "/" + id, null), 404, "RESOURCE_NOT_FOUND");
        JsonNode republished = updateOk(ADMIN_MOMENTS, id, momentPayload(title("published-at-edited"), List.of(), 0, true));
        assertEquals("2024-05-06T07:08:09.123Z", republished.path("publishedAt").asText(), "republish keeps first publish time");
    }

    /** Collects every item id across all pages of a list endpoint, requesting the maximum page size. */
    protected List<String> allIds(String listPath, String token) {
        List<String> ids = new ArrayList<>();
        int page = 1;
        while (page < 1000) {
            String sep = listPath.contains("?") ? "&" : "?";
            ResponseEntity<JsonNode> response = getJson(listPath + sep + "page=" + page + "&size=100", token);
            assertEquals(200, response.getStatusCode().value(), "list status " + listPath);
            JsonNode body = response.getBody();
            assertNotNull(body);
            for (JsonNode item : body.path("items")) {
                ids.add(item.path("id").asText());
            }
            if (page * 100L >= body.path("total").asLong() || body.path("items").size() == 0) {
                break;
            }
            page++;
        }
        return ids;
    }

    private List<String> allPublicIds(String listPath) {
        return allIds(listPath, null);
    }
}
