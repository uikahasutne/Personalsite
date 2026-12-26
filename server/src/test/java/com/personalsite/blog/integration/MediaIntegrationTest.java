package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.support.LocalTestEnvironment;
import com.personalsite.blog.support.MediaFixtures;
import com.personalsite.blog.support.TestJwtFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.auth.rate-limit.max-attempts=1000",
                "app.auth.rate-limit.window=PT1M"
        })
@ContextConfiguration(initializers = LocalTestEnvironment.Initializer.class)
class MediaIntegrationTest extends MediaIntegrationSupport {

    private static final Path STORAGE_DIR = createTempStorageDir();
    private static final long MAX_BYTES = 8L * 1024 * 1024;

    @DynamicPropertySource
    static void mediaStorageProperties(DynamicPropertyRegistry registry) {
        registry.add("app.media.storage-dir", STORAGE_DIR::toString);
    }

    @AfterAll
    static void removeTempStorageDir() {
        try (var walk = Files.walk(STORAGE_DIR)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // Best-effort cleanup of the class temp directory.
                }
            });
        } catch (IOException ignored) {
            // Best-effort cleanup of the class temp directory.
        }
    }

    @Test
    void privateMediaRequiresLiveAdminUntilPublished() {
        String url = uploadPng(uniqueName("private.png"), 4, 4).getBody().path("url").asText();
        String slug = slug("private");
        String content = "![image](" + url + ")";
        String category = term("private");
        JsonNode article = createArticleOk(slug, "private", content, null, category, List.of(), "PRIVATE");
        assertEquals(404, getMediaBytes(url).getStatusCode().value());
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(adminToken);
        var request = new org.springframework.http.HttpEntity<>(headers);
        var preview = rest.exchange(url, org.springframework.http.HttpMethod.GET, request, byte[].class);
        assertEquals(200, preview.getStatusCode().value());
        assertTrue(preview.getHeaders().getCacheControl().contains("no-store"));
        assertEquals(204, postJson("/api/v1/admin/auth/logout", Map.of(), adminToken).getStatusCode().value());
        assertEquals(404, rest.exchange(url, org.springframework.http.HttpMethod.GET, request, byte[].class)
                .getStatusCode().value());
        adminToken = loginAdmin();
        updateArticleOk(article.path("id").asText(), slug, "private", "updated", null, category, List.of(), "PRIVATE");
        assertEquals(404, getMediaBytes(url).getStatusCode().value());
        updateArticleOk(article.path("id").asText(), slug, "public", content, null, category, List.of(), "PUBLISHED");
        assertEquals(200, getMediaBytes(url).getStatusCode().value());
    }

    @Test
    void uploadPngNormalizesStripsMetadataAndIsImmediatelyPublic() throws Exception {
        String originalName = uniqueName("验收配图.png");
        byte[] original = MediaFixtures.pngWithTextChunk(3, 2, "T07M-PNG-META-MARKER");
        assertTrue(MediaFixtures.containsAscii(original, "T07M-PNG-META-MARKER"), "fixture carries metadata");

        ResponseEntity<JsonNode> response = upload("C:\\fakepath\\..\\" + originalName, "image/png", original, adminToken);
        assertEquals(201, response.getStatusCode().value(), "upload status");
        JsonNode media = response.getBody();
        assertNotNull(media, "upload body");
        assertMediaShape(media);
        assertEquals(originalName, media.path("originalName").asText(), "path segments stripped from original name");
        assertEquals("image/png", media.path("mimeType").asText(), "detected mime type");
        assertEquals(3, media.path("width").asInt(), "width");
        assertEquals(2, media.path("height").asInt(), "height");
        String url = media.path("url").asText();
        String key = keyFromUrl(url);
        assertTrue(key.matches("[0-9a-f]{32}"), "key is lowercase 32 hex");
        assertFalse(media.toString().contains(STORAGE_DIR.toString()), "response never exposes storage path");
        assertFalse(media.toString().contains("storageKey"), "response never exposes storage key field");
        assertFalse(media.toString().contains("storage_key"), "response never exposes storage key field");
        assertFalse(response.getHeaders().toString().contains(STORAGE_DIR.toString()),
                "headers never expose storage path");

        // Uploaded media is immediately accessible through the public link without auth.
        ResponseEntity<byte[]> binary = getMediaBytes(url);
        assertEquals(200, binary.getStatusCode().value(), "public media GET status");
        assertTrue(MediaType.IMAGE_PNG.isCompatibleWith(binary.getHeaders().getContentType()), "public mime type");
        byte[] served = binary.getBody();
        assertNotNull(served, "served bytes");
        assertEquals(media.path("sizeBytes").asLong(), served.length, "sizeBytes matches normalized payload");
        assertFalse(MediaFixtures.containsAscii(served, "T07M-PNG-META-MARKER"), "metadata stripped");
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(served));
        assertNotNull(decoded, "served bytes decode as image");
        assertEquals(3, decoded.getWidth());
        assertEquals(2, decoded.getHeight());
        assertTrue(binary.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL).contains("no-store"), "permissions can change");
        assertEquals("nosniff", binary.getHeaders().getFirst("X-Content-Type-Options"), "nosniff header");
        assertFalse(binary.getHeaders().toString().contains(STORAGE_DIR.toString()), "no storage path in headers");

        // Admin list query by original name returns the exact Media shape and no storage path.
        ResponseEntity<JsonNode> list = getJson(ADMIN_MEDIA + "?q=" + query(originalName), adminToken);
        assertEquals(200, list.getStatusCode().value(), "admin list status");
        JsonNode page = list.getBody();
        assertPageShape(page, 1, 20, 1);
        JsonNode item = page.path("items").get(0);
        assertMediaShape(item);
        assertEquals(media.path("id").asText(), item.path("id").asText());
        assertEquals(url, item.path("url").asText());
        assertFalse(page.toString().contains(STORAGE_DIR.toString()), "list never exposes storage path");
        assertTrue(Instant.parse(media.path("createdAt").asText()).isAfter(Instant.parse("2020-01-01T00:00:00Z")));
    }

    @Test
    void uploadJpegDetectsContentDisguisedAsPngAndRejectsFakeOrOtherFormats() throws Exception {
        String disguisedName = uniqueName("伪装成png.png");
        ResponseEntity<JsonNode> jpegResponse = upload(disguisedName, "image/png",
                MediaFixtures.jpegWithComment("T07M-JPEG-COMMENT-MARKER"), adminToken);
        assertEquals(201, jpegResponse.getStatusCode().value(), "jpeg upload status");
        JsonNode jpeg = jpegResponse.getBody();
        assertMediaShape(jpeg);
        assertEquals(disguisedName, jpeg.path("originalName").asText(), "original filename preserved");
        assertEquals("image/jpeg", jpeg.path("mimeType").asText(), "mime type detected from content");
        assertEquals(4, jpeg.path("width").asInt());
        assertEquals(3, jpeg.path("height").asInt());
        ResponseEntity<byte[]> binary = getMediaBytes(jpeg.path("url").asText());
        assertEquals(200, binary.getStatusCode().value());
        assertTrue(MediaType.IMAGE_JPEG.isCompatibleWith(binary.getHeaders().getContentType()),
                "served as image/jpeg");
        assertFalse(MediaFixtures.containsAscii(binary.getBody(), "T07M-JPEG-COMMENT-MARKER"),
                "jpeg metadata stripped");
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(binary.getBody()));
        assertNotNull(decoded);
        assertEquals(4, decoded.getWidth());
        assertEquals(3, decoded.getHeight());

        assertError(upload(uniqueName("fake.png"), "image/png", MediaFixtures.invalidText(), adminToken),
                400, "INVALID_IMAGE");
        assertError(upload(uniqueName("script.svg"), "image/svg+xml", MediaFixtures.svg(), adminToken),
                400, "INVALID_IMAGE");
        assertError(upload(uniqueName("anim.gif"), "image/gif", MediaFixtures.gif(), adminToken),
                400, "INVALID_IMAGE");
        assertError(upload(uniqueName("bitmap.bmp"), "image/bmp", MediaFixtures.bmp(), adminToken),
                400, "INVALID_IMAGE");
        assertError(upload(uniqueName("empty.png"), "image/png", new byte[0], adminToken),
                400, "INVALID_IMAGE");
        assertEquals(1, countOwnMediaRows(), "only the valid content-detected jpeg was persisted");
    }

    @Test
    void mediaAdminPermissionsAndRequestValidation() {
        byte[] png = MediaFixtures.png(1, 1, Color.GREEN);
        String username = LocalTestEnvironment.required("ADMIN_USERNAME");
        String secret = LocalTestEnvironment.required("JWT_SECRET");
        Integer version = jdbcTemplate.queryForObject(
                "SELECT token_version FROM admin_user WHERE username = ?", Integer.class, username);
        int currentVersion = version == null ? 0 : version;
        Instant now = Instant.now();
        String userToken = TestJwtFactory.token(username, "USER", currentVersion,
                now, now.plusSeconds(600), "personal-blog", secret);
        String expiredAdminToken = TestJwtFactory.token(username, "ADMIN", currentVersion,
                now.minusSeconds(1800), now.minusSeconds(900), "personal-blog", secret);

        assertError(upload(uniqueName("noauth.png"), "image/png", png, null), 401, "UNAUTHORIZED");
        assertError(getJson(ADMIN_MEDIA, null), 401, "UNAUTHORIZED");
        assertError(deleteJson(ADMIN_MEDIA + "/1", null), 401, "UNAUTHORIZED");
        assertError(upload(uniqueName("bad.png"), "image/png", png, "not-a-jwt"), 401, "UNAUTHORIZED");
        assertError(upload(uniqueName("expired.png"), "image/png", png, expiredAdminToken), 401, "UNAUTHORIZED");
        assertError(upload(uniqueName("user.png"), "image/png", png, userToken), 403, "FORBIDDEN");
        assertError(getJson(ADMIN_MEDIA, userToken), 403, "FORBIDDEN");
        assertError(deleteJson(ADMIN_MEDIA + "/1", userToken), 403, "FORBIDDEN");

        // Missing/multiple/unknown parts are rejected without storing anything.
        assertError(uploadMultipart(new LinkedMultiValueMap<>(), adminToken), 400, "VALIDATION_ERROR");
        MultiValueMap<String, Object> textOnly = new LinkedMultiValueMap<>();
        textOnly.add("caption", "only a text field");
        assertError(uploadMultipart(textOnly, adminToken), 400, "VALIDATION_ERROR");

        MultiValueMap<String, Object> withExtra = new LinkedMultiValueMap<>();
        withExtra.add("file", filePart(uniqueName("extra.png"), "image/png", png));
        withExtra.add("caption", "unexpected field");
        assertError(uploadMultipart(withExtra, adminToken), 400, "VALIDATION_ERROR");

        MultiValueMap<String, Object> multipleFiles = new LinkedMultiValueMap<>();
        multipleFiles.add("file", filePart(uniqueName("m1.png"), "image/png", png));
        multipleFiles.add("file", filePart(uniqueName("m2.png"), "image/png", png));
        assertError(uploadMultipart(multipleFiles, adminToken), 400, "VALIDATION_ERROR");

        MultiValueMap<String, Object> wrongField = new LinkedMultiValueMap<>();
        wrongField.add("avatar", filePart(uniqueName("avatar.png"), "image/png", png));
        assertError(uploadMultipart(wrongField, adminToken), 400, "VALIDATION_ERROR");

        MultiValueMap<String, Object> wrongFieldWithFile = new LinkedMultiValueMap<>();
        wrongFieldWithFile.add("file", filePart(uniqueName("ok.png"), "image/png", png));
        wrongFieldWithFile.add("avatar", filePart(uniqueName("avatar2.png"), "image/png", png));
        assertError(uploadMultipart(wrongFieldWithFile, adminToken), 400, "VALIDATION_ERROR");

        assertError(postRaw(ADMIN_MEDIA, "{\"file\":\"x\"}", MediaType.APPLICATION_JSON, adminToken),
                415, "UNSUPPORTED_MEDIA_TYPE");
        assertError(postRaw(ADMIN_MEDIA, "not-multipart", MediaType.TEXT_PLAIN, adminToken),
                415, "UNSUPPORTED_MEDIA_TYPE");

        // Invalid original filenames (after path stripping) are rejected as validation errors.
        assertError(upload("..", "image/png", png, adminToken), 400, "VALIDATION_ERROR");
        assertError(upload("C:\\fakepath\\..", "image/png", png, adminToken), 400, "VALIDATION_ERROR");
        assertError(upload("dir/", "image/png", png, adminToken), 400, "VALIDATION_ERROR");
        assertError(upload(namePrefix + "bad\u0001.png", "image/png", png, adminToken), 400, "VALIDATION_ERROR");
        assertError(upload(namePrefix + "a".repeat(256) + ".png", "image/png", png, adminToken),
                400, "VALIDATION_ERROR");

        // Path traversal segments are stripped to a safe basename instead of touching other paths.
        ResponseEntity<JsonNode> traversal = upload("..\\..\\..\\" + uniqueName("traversal.png"),
                "image/png", png, adminToken);
        assertEquals(201, traversal.getStatusCode().value(), "traversal filename sanitized to basename");
        assertEquals(uniqueName("traversal.png"), traversal.getBody().path("originalName").asText());

        // List/delete parameter validation (unknown fields, duplicates, out-of-range values).
        assertError(getJson(ADMIN_MEDIA + "?page=0", adminToken), 400, "VALIDATION_ERROR");
        assertError(getJson(ADMIN_MEDIA + "?size=101", adminToken), 400, "VALIDATION_ERROR");
        assertError(getJson(ADMIN_MEDIA + "?q=" + query("x".repeat(101)), adminToken), 400, "VALIDATION_ERROR");
        assertError(getJson(ADMIN_MEDIA + "?foo=bar", adminToken), 400, "VALIDATION_ERROR");
        assertError(getJson(ADMIN_MEDIA + "?page=1&page=2", adminToken), 400, "VALIDATION_ERROR");
        assertError(deleteJson(ADMIN_MEDIA + "/abc", adminToken), 400, "VALIDATION_ERROR");
        assertError(deleteJson(ADMIN_MEDIA + "/99999999999999999999999", adminToken), 400, "VALIDATION_ERROR");
        assertError(deleteJson(ADMIN_MEDIA + "/1?unexpected=1", adminToken), 400, "VALIDATION_ERROR");

        assertEquals(1, countOwnMediaRows(), "only the sanitized traversal upload persisted");
    }

    @Test
    void uploadEnforcesByteSideAndTotalPixelLimits() {
        ResponseEntity<JsonNode> maxSide = uploadPng(uniqueName("max-side.png"), 8192, 1);
        assertEquals(201, maxSide.getStatusCode().value(), "exact max side accepted");
        assertEquals(8192, maxSide.getBody().path("width").asInt());
        assertEquals(1, maxSide.getBody().path("height").asInt());

        assertError(uploadPng(uniqueName("too-wide.png"), 8193, 1), 400, "INVALID_IMAGE");
        assertError(upload(uniqueName("header-wide.png"), "image/png",
                MediaFixtures.pngHeaderOnly(8193, 1), adminToken), 400, "INVALID_IMAGE");
        assertError(upload(uniqueName("too-many-pixels.png"), "image/png",
                MediaFixtures.pngHeaderOnly(5000, 4001), adminToken), 400, "INVALID_IMAGE");

        byte[] oversized = new byte[(int) MAX_BYTES + 1];
        ResponseEntity<JsonNode> tooLarge = upload(uniqueName("too-big.png"), "image/png", oversized, adminToken);
        assertError(tooLarge, 413, "FILE_TOO_LARGE");

        assertEquals(1, countOwnMediaRows(), "only the boundary-valid image persisted");
    }

    @Test
    void listFiltersPaginatesEscapesWildcardsAndOrdersByCreatedAtThenIdDesc() {
        ResponseEntity<JsonNode> aResponse = uploadPng(uniqueName("a%percent.png"), 1, 1);
        ResponseEntity<JsonNode> bResponse = uploadPng(uniqueName("b_under.png"), 1, 1);
        ResponseEntity<JsonNode> cResponse = uploadPng(uniqueName("cplain.png"), 1, 1);
        assertEquals(201, aResponse.getStatusCode().value());
        assertEquals(201, bResponse.getStatusCode().value());
        assertEquals(201, cResponse.getStatusCode().value());
        String aId = aResponse.getBody().path("id").asText();
        String bId = bResponse.getBody().path("id").asText();
        String cId = cResponse.getBody().path("id").asText();
        jdbcTemplate.update("UPDATE media SET created_at = ? WHERE id = ?",
                LocalDateTime.of(2099, 1, 1, 0, 0, 2), Long.valueOf(aId));
        jdbcTemplate.update("UPDATE media SET created_at = ? WHERE id = ?",
                LocalDateTime.of(2099, 1, 1, 0, 0, 1), Long.valueOf(bId));
        jdbcTemplate.update("UPDATE media SET created_at = ? WHERE id = ?",
                LocalDateTime.of(2099, 1, 1, 0, 0, 1), Long.valueOf(cId));

        ResponseEntity<JsonNode> all = getJson(ADMIN_MEDIA + "?q=" + query(namePrefix), adminToken);
        assertEquals(200, all.getStatusCode().value(), "list status");
        JsonNode page = all.getBody();
        assertPageShape(page, 1, 20, 3);
        assertEquals(List.of(aId, cId, bId),
                List.of(page.path("items").get(0).path("id").asText(),
                        page.path("items").get(1).path("id").asText(),
                        page.path("items").get(2).path("id").asText()),
                "created_at desc, id desc tie-break");
        for (JsonNode item : page.path("items")) {
            assertMediaShape(item);
        }

        JsonNode page1 = getJson(ADMIN_MEDIA + "?q=" + query(namePrefix) + "&size=2&page=1", adminToken).getBody();
        assertPageShape(page1, 1, 2, 3);
        assertEquals(aId, page1.path("items").get(0).path("id").asText());
        assertEquals(cId, page1.path("items").get(1).path("id").asText());
        JsonNode page2 = getJson(ADMIN_MEDIA + "?q=" + query(namePrefix) + "&size=2&page=2", adminToken).getBody();
        assertPageShape(page2, 2, 2, 3);
        assertEquals(bId, page2.path("items").get(0).path("id").asText());

        // q treats % and _ literally, never as LIKE wildcards; surrounding whitespace is trimmed.
        // Decoys would match a wildcard interpretation of the queries below, but not the literal one.
        assertEquals(201, uploadPng(uniqueName("aXpercent.png"), 1, 1).getStatusCode().value());
        assertEquals(201, uploadPng(uniqueName("bXunder.png"), 1, 1).getStatusCode().value());

        // Literal "a%p" matches only "a%percent.png"; a wildcard '%' would also match "aXpercent.png".
        JsonNode percentOnly = getJson(ADMIN_MEDIA + "?q=" + query(namePrefix + "a%p"), adminToken).getBody();
        assertPageShape(percentOnly, 1, 20, 1);
        assertEquals(aId, percentOnly.path("items").get(0).path("id").asText());
        // Literal "b_under" matches only "b_under.png"; a wildcard '_' would also match "bXunder.png".
        JsonNode underscoreOnly = getJson(ADMIN_MEDIA + "?q=" + query(namePrefix + "b_under"), adminToken).getBody();
        assertPageShape(underscoreOnly, 1, 20, 1);
        assertEquals(bId, underscoreOnly.path("items").get(0).path("id").asText());
        JsonNode trimmed = getJson(ADMIN_MEDIA + "?q=" + query("  " + namePrefix + "cplain  "), adminToken).getBody();
        assertPageShape(trimmed, 1, 20, 1);
        assertEquals(cId, trimmed.path("items").get(0).path("id").asText());
    }

    @Test
    void noteCoverSurvivesPublicationAndBlocksDeletionUntilCleared() {
        var image = uploadPng(uniqueName("cover.png"), 8, 6).getBody();
        String url = image.path("url").asText();
        String media = ADMIN_MEDIA + "/" + image.path("id").asText();
        var data = articlePayload(slug("cover"), "封面", "正文", null, term("封面"), null, "DRAFT");
        data.put("contentType", "NOTE");
        data.put("coverUrl", url);
        var draft = postJson(ADMIN_ARTICLES, data, adminToken).getBody();
        assertEquals(url, draft.path("coverUrl").asText());
        String path = ADMIN_ARTICLES + "/" + draft.path("id").asText();
        assertError(deleteJson(media, adminToken), 409, "MEDIA_IN_USE");
        data.put("status", "PUBLISHED");
        data.remove("coverUrl");
        assertEquals(200, putJson(path, data, adminToken).getStatusCode().value());
        assertEquals(url, getJson("/api/v1/articles/" + slug("cover"), null).getBody().path("coverUrl").asText());
        data.put("coverUrl", "https://example.org/file.png");
        assertEquals(400, putJson(path, data, adminToken).getStatusCode().value());
        data.put("coverUrl", "");
        assertEquals("", putJson(path, data, adminToken).getBody().path("coverUrl").asText());
        String categoryPath = "/api/v1/admin/categories/" + draft.path("category").path("id").asText() + "/cover";
        assertEquals(200, putJson(categoryPath, java.util.Map.of("coverUrl", url), adminToken).getStatusCode().value());
        assertEquals(url, getJson("/api/v1/articles/" + slug("cover"), null).getBody().path("category").path("coverUrl").asText());
        assertError(deleteJson(media, adminToken), 409, "MEDIA_IN_USE");
        assertEquals(200, putJson(categoryPath, java.util.Map.of("coverUrl", ""), adminToken).getStatusCode().value());
        assertEquals(204, deleteJson(media, adminToken).getStatusCode().value());
    }

    @Test
    void deleteRemovesUnusedMediaAndBlocksArticleReferencesIncludingDrafts() {
        // Unused media delete + missing cases.
        ResponseEntity<JsonNode> unused = uploadPng(uniqueName("unused.png"), 2, 2);
        assertEquals(201, unused.getStatusCode().value());
        String unusedId = unused.getBody().path("id").asText();
        String unusedKey = keyFromUrl(unused.getBody().path("url").asText());

        ResponseEntity<JsonNode> deleted = deleteJson(ADMIN_MEDIA + "/" + unusedId, adminToken);
        assertEquals(204, deleted.getStatusCode().value(), "delete status");
        assertNull(deleted.getBody(), "204 has no body");
        assertNull(storageService.get(unusedKey), "storage object removed");
        assertError(getJson(PUBLIC_MEDIA + "/" + unusedKey, null), 404, "MEDIA_NOT_FOUND");
        assertError(deleteJson(ADMIN_MEDIA + "/" + unusedId, adminToken), 404, "MEDIA_NOT_FOUND");
        assertError(deleteJson(ADMIN_MEDIA + "/999999999", adminToken), 404, "MEDIA_NOT_FOUND");
        JsonNode unusedList = getJson(ADMIN_MEDIA + "?q=" + query(uniqueName("unused.png")), adminToken).getBody();
        assertPageShape(unusedList, 1, 20, 0);

        // Draft article reference blocks deletion.
        ResponseEntity<JsonNode> referenced = uploadPng(uniqueName("referenced.png"), 2, 2);
        assertEquals(201, referenced.getStatusCode().value());
        String referencedId = referenced.getBody().path("id").asText();
        String referencedUrl = referenced.getBody().path("url").asText();
        String referencedKey = keyFromUrl(referencedUrl);
        String articleSlug = slug("ref-draft");
        String category = term("分类");
        List<String> tags = List.of(term("标签"));
        JsonNode draft = createArticleOk(articleSlug, "T07M 引用文章 " + runToken,
                "![插图](" + referencedUrl + ")", null, category, tags, "DRAFT");
        String articleId = draft.path("id").asText();

        assertError(deleteJson(ADMIN_MEDIA + "/" + referencedId, adminToken), 409, "MEDIA_IN_USE");
        assertEquals(200, getMediaBytes(referencedUrl).getStatusCode().value(), "media still public while referenced");
        assertEquals(1, countOwnMediaRows(), "media row still present while referenced");

        // Published reference also blocks deletion.
        updateArticleOk(articleId, articleSlug, "T07M 引用文章 " + runToken,
                "![插图](" + referencedUrl + ")", null, category, tags, "PUBLISHED");
        assertError(deleteJson(ADMIN_MEDIA + "/" + referencedId, adminToken), 409, "MEDIA_IN_USE");

        // Excerpt reference also blocks deletion (all article text fields are checked).
        updateArticleOk(articleId, articleSlug, "T07M 引用文章 " + runToken,
                "no media url in markdown", "摘要包含 " + referencedUrl, category, tags, "PUBLISHED");
        assertError(deleteJson(ADMIN_MEDIA + "/" + referencedId, adminToken), 409, "MEDIA_IN_USE");

        // Removing the last reference allows deletion and removes the stored payload.
        updateArticleOk(articleId, articleSlug, "T07M 引用文章 " + runToken,
                "no media url in markdown", "clean excerpt", category, tags, "PUBLISHED");
        ResponseEntity<JsonNode> deletedReferenced = deleteJson(ADMIN_MEDIA + "/" + referencedId, adminToken);
        assertEquals(204, deletedReferenced.getStatusCode().value(), "delete after reference removed");
        assertNull(storageService.get(referencedKey), "referenced storage object removed after release");
        assertError(getJson(PUBLIC_MEDIA + "/" + referencedKey, null), 404, "MEDIA_NOT_FOUND");

        // Title reference is protected too.
        ResponseEntity<JsonNode> titled = uploadPng(uniqueName("title-ref.png"), 2, 2);
        assertEquals(201, titled.getStatusCode().value());
        String titledId = titled.getBody().path("id").asText();
        String titledUrl = titled.getBody().path("url").asText();
        String titledSlug = slug("ref-title");
        JsonNode titleArticle = createArticleOk(titledSlug, "标题引用 " + titledUrl,
                "body", null, term("标题分类"), List.of(term("标题标签")), "DRAFT");
        String titleArticleId = titleArticle.path("id").asText();
        assertError(deleteJson(ADMIN_MEDIA + "/" + titledId, adminToken), 409, "MEDIA_IN_USE");
        updateArticleOk(titleArticleId, titledSlug, "标题无引用 " + runToken,
                "body", null, term("标题分类"), List.of(term("标题标签")), "DRAFT");
        assertEquals(204, deleteJson(ADMIN_MEDIA + "/" + titledId, adminToken).getStatusCode().value());
        assertError(getJson(PUBLIC_MEDIA + "/" + keyFromUrl(titledUrl), null), 404, "MEDIA_NOT_FOUND");
    }

    @Test
    void missingMediaAndInvalidMediaErrorsUseUnifiedShapeAndTrilingualMessages() {
        String missingKey = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        ResponseEntity<JsonNode> zh = getJson(PUBLIC_MEDIA + "/" + missingKey, null);
        assertError(zh, 404, "MEDIA_NOT_FOUND");
        assertEquals("媒体资源不存在", zh.getBody().path("message").asText());

        ResponseEntity<JsonNode> en = getJsonWithLanguage(PUBLIC_MEDIA + "/" + missingKey, null, "en");
        assertError(en, 404, "MEDIA_NOT_FOUND");
        assertEquals("Media resource not found", en.getBody().path("message").asText());

        ResponseEntity<JsonNode> ja = getJsonWithLanguage(PUBLIC_MEDIA + "/" + missingKey, null, "ja");
        assertError(ja, 404, "MEDIA_NOT_FOUND");
        assertEquals("メディアリソースが見つかりません", ja.getBody().path("message").asText());

        // Invalid keys are treated as missing resources, never as path lookups.
        assertError(getJson(PUBLIC_MEDIA + "/not-a-valid-key", null), 404, "MEDIA_NOT_FOUND");
        assertError(getJson(PUBLIC_MEDIA + "/ABCDEF0123456789ABCDEF0123456789", null), 404, "MEDIA_NOT_FOUND");
        assertError(getJson(PUBLIC_MEDIA + "/" + missingKey + ".png", null), 404, "MEDIA_NOT_FOUND");
    }

    private static Path createTempStorageDir() {
        try {
            return Files.createTempDirectory("t07m-media-it-");
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to create temp media storage dir", ex);
        }
    }
}
