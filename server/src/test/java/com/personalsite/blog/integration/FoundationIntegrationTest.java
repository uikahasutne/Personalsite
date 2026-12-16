package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.support.LocalTestEnvironment;
import com.personalsite.blog.support.TestJwtFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
class FoundationIntegrationTest {

    private static final String ISSUER = "personal-blog";
    private static final String LOGIN_PATH = "/api/v1/admin/auth/login";
    private static final String ME_PATH = "/api/v1/admin/auth/me";
    private static final String LOGOUT_PATH = "/api/v1/admin/auth/logout";
    private static final String HEALTH_PATH = "/api/v1/health";

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void healthReturnsUpWithRequestId() {
        ResponseEntity<JsonNode> response = get(HEALTH_PATH, null, null);
        assertEquals(200, response.getStatusCode().value(), "health status");
        JsonNode body = response.getBody();
        assertNotNull(body, "health body");
        assertEquals(1, body.size(), "health field count");
        assertEquals("UP", body.path("status").asText(), "health status field");
        assertRequestId(response, null);
        assertNoCorsOrCookie(response);
    }

    @Test
    void loginReturnsTokenAndMeWorks() {
        ResponseEntity<JsonNode> login = login(adminUsername(), adminPassword(), null);
        assertEquals(200, login.getStatusCode().value(), "login status");
        JsonNode body = login.getBody();
        assertNotNull(body, "login body");
        assertEquals(3, body.size(), "login field count");
        String token = body.path("accessToken").asText();
        assertFalse(token.isBlank(), "accessToken present");
        assertEquals(3, token.split("\\.").length, "JWT has three segments");
        assertEquals(adminUsername(), body.path("username").asText(), "login username");
        Instant expiresAt = Instant.parse(body.path("expiresAt").asText());
        Duration remaining = Duration.between(Instant.now(), expiresAt);
        assertTrue(remaining.toSeconds() > 14 * 60 && remaining.toSeconds() <= 15 * 60 + 5,
                "expiresAt must be roughly 15 minutes ahead");
        assertRequestId(login, null);
        assertNoCorsOrCookie(login);

        ResponseEntity<JsonNode> me = get(ME_PATH, token, null);
        assertEquals(200, me.getStatusCode().value(), "me status");
        JsonNode meBody = me.getBody();
        assertNotNull(meBody, "me body");
        assertEquals(2, meBody.size(), "me field count");
        assertEquals(adminUsername(), meBody.path("username").asText(), "me username");
        assertEquals("ADMIN", meBody.path("role").asText(), "me role");
        assertRequestId(me, null);
        assertNoCorsOrCookie(me);
    }

    @Test
    void wrongCredentialsReturnUnifiedInvalidCredentials() {
        ResponseEntity<JsonNode> wrongPassword = login(adminUsername(), "definitely-wrong-password", null);
        assertError(wrongPassword, 401, "INVALID_CREDENTIALS", null);

        ResponseEntity<JsonNode> unknownUser = login("missing-admin-for-test", "some-password-for-test", null);
        assertError(unknownUser, 401, "INVALID_CREDENTIALS", null);
        assertEquals(wrongPassword.getBody().path("message").asText(),
                unknownUser.getBody().path("message").asText(),
                "invalid credential messages must be identical");
    }

    @Test
    void invalidLoginInputReturnsValidationError() {
        assertError(postJson(LOGIN_PATH, Map.of(), null, null), 400, "VALIDATION_ERROR", null);
        assertError(postJson(LOGIN_PATH, Map.of("username", adminUsername(), "password", ""), null, null),
                400, "VALIDATION_ERROR", null);
        assertError(postJson(LOGIN_PATH, Map.of("username", "", "password", "some-password"), null, null),
                400, "VALIDATION_ERROR", null);
        assertError(postJson(LOGIN_PATH, Map.of("username", adminUsername(), "password", "x".repeat(73)), null, null),
                400, "VALIDATION_ERROR", null);
        assertError(postJson(LOGIN_PATH, Map.of("username", "u".repeat(65), "password", "some-password"), null, null),
                400, "VALIDATION_ERROR", null);
        assertError(postJson(LOGIN_PATH, Map.of("username", adminUsername(), "password", "密".repeat(40)), null, null),
                400, "VALIDATION_ERROR", null);
        assertError(postJson(LOGIN_PATH, "{", null, null), 400, "VALIDATION_ERROR", null);
        assertError(postJson(LOGIN_PATH, "{\"username\":1,\"password\":true}", null, null),
                400, "VALIDATION_ERROR", null);
        assertError(postRaw(LOGIN_PATH, "not-json", MediaType.TEXT_PLAIN, null, null),
                415, "UNSUPPORTED_MEDIA_TYPE", null);

        assertError(postJson(HEALTH_PATH, Map.of(), null, null), 405, "METHOD_NOT_ALLOWED", null);
        assertError(get("/api/v1/not-a-real-endpoint", null, null), 404, "NOT_FOUND", null);
        assertError(get("/api/v1/admin/not-a-real-endpoint", null, null), 401, "UNAUTHORIZED", null);
    }

    @Test
    void protectedEndpointsRequireValidBearerToken() {
        assertError(get(ME_PATH, null, null), 401, "UNAUTHORIZED", null);
        assertError(postJson(LOGOUT_PATH, null, null, null), 401, "UNAUTHORIZED", null);

        assertError(getWithAuthorization(ME_PATH, "Basic dXNlcjpwYXNz"), 401, "UNAUTHORIZED", null);
        assertError(getWithAuthorization(ME_PATH, "Bearer not-a-jwt"), 401, "UNAUTHORIZED", null);
        assertError(getWithAuthorization(ME_PATH, "Bearer a.b.c"), 401, "UNAUTHORIZED", null);

        String secret = LocalTestEnvironment.required("JWT_SECRET");
        int currentVersion = currentTokenVersion();
        Instant now = Instant.now();

        String wrongSignature = TestJwtFactory.token(adminUsername(), "ADMIN", currentVersion,
                now, now.plusSeconds(600), ISSUER, secret + "-tampered-secret-suffix");
        assertError(get(ME_PATH, wrongSignature, null), 401, "UNAUTHORIZED", null);

        String wrongVersion = TestJwtFactory.token(adminUsername(), "ADMIN", currentVersion + 1,
                now, now.plusSeconds(600), ISSUER, secret);
        assertError(get(ME_PATH, wrongVersion, null), 401, "UNAUTHORIZED", null);

        String expired = TestJwtFactory.token(adminUsername(), "ADMIN", currentVersion,
                now.minusSeconds(1800), now.minusSeconds(900), ISSUER, secret);
        assertError(get(ME_PATH, expired, null), 401, "UNAUTHORIZED", null);

        String wrongIssuer = TestJwtFactory.token(adminUsername(), "ADMIN", currentVersion,
                now, now.plusSeconds(600), "other-issuer", secret);
        assertError(get(ME_PATH, wrongIssuer, null), 401, "UNAUTHORIZED", null);

        String unknownUser = TestJwtFactory.token("no-such-admin-user", "ADMIN", 0,
                now, now.plusSeconds(600), ISSUER, secret);
        assertError(get(ME_PATH, unknownUser, null), 401, "UNAUTHORIZED", null);
    }

    @Test
    void nonAdminRoleReceivesForbidden() {
        String secret = LocalTestEnvironment.required("JWT_SECRET");
        Instant now = Instant.now();
        String userToken = TestJwtFactory.token(adminUsername(), "USER", currentTokenVersion(),
                now, now.plusSeconds(600), ISSUER, secret);
        assertError(get(ME_PATH, userToken, null), 403, "FORBIDDEN", null);
        assertError(postJson(LOGOUT_PATH, null, userToken, null), 403, "FORBIDDEN", null);
    }

    @Test
    void logoutRevokesTokenAndReplayIsRejected() {
        int versionBefore = currentTokenVersion();
        String token = loginToken(adminUsername(), adminPassword());

        ResponseEntity<JsonNode> meBefore = get(ME_PATH, token, null);
        assertEquals(200, meBefore.getStatusCode().value(), "me before logout");

        ResponseEntity<JsonNode> logout = postJson(LOGOUT_PATH, null, token, null);
        assertEquals(204, logout.getStatusCode().value(), "logout status");
        assertNull(logout.getBody(), "logout must not return a body");
        assertTrue(header(logout, "X-Request-Id") != null && !header(logout, "X-Request-Id").isBlank(),
                "logout request id header");

        assertEquals(versionBefore + 1, currentTokenVersion(), "logout increments token_version");

        assertError(get(ME_PATH, token, null), 401, "UNAUTHORIZED", null);
        assertError(postJson(LOGOUT_PATH, null, token, null), 401, "UNAUTHORIZED", null);

        String newToken = loginToken(adminUsername(), adminPassword());
        assertNotEquals(token, newToken, "new login issues a fresh token");
        assertEquals(200, get(ME_PATH, newToken, null).getStatusCode().value(), "new token works");
        assertError(get(ME_PATH, token, null), 401, "UNAUTHORIZED", null);
    }

    @Test
    void disabledAdminIsRejectedForTokensAndLogin() {
        String token = loginToken(adminUsername(), adminPassword());
        try {
            jdbcTemplate.update("UPDATE admin_user SET enabled = 0 WHERE username = ?", adminUsername());
            assertError(get(ME_PATH, token, null), 401, "UNAUTHORIZED", null);
            assertError(login(adminUsername(), adminPassword(), null), 401, "INVALID_CREDENTIALS", null);
        } finally {
            jdbcTemplate.update("UPDATE admin_user SET enabled = 1 WHERE username = ?", adminUsername());
        }
        assertEquals(200, get(ME_PATH, token, null).getStatusCode().value(),
                "token works again once the account is re-enabled (version unchanged)");
    }

    @Test
    void requestIdsAreServerGeneratedAndUnique() {
        String spoofed = "client-supplied-request-id";
        ResponseEntity<JsonNode> first = get(HEALTH_PATH, null, spoofed);
        assertEquals(200, first.getStatusCode().value(), "health status");
        String firstId = header(first, "X-Request-Id");
        assertNotNull(firstId, "request id header");
        assertNotEquals(spoofed, firstId, "server must ignore client X-Request-Id");
        assertFalse(firstId.isBlank(), "request id non-blank");

        ResponseEntity<JsonNode> second = get(HEALTH_PATH, null, spoofed);
        String secondId = header(second, "X-Request-Id");
        assertNotEquals(firstId, secondId, "each request gets a fresh request id");

        ResponseEntity<JsonNode> error = get(ME_PATH, null, spoofed);
        assertError(error, 401, "UNAUTHORIZED", spoofed);
    }

    @Test
    void openApiDocsReflectTheContractInLocalProfile() {
        ResponseEntity<JsonNode> docs = get("/v3/api-docs", null, null);
        assertEquals(200, docs.getStatusCode().value(), "api-docs status");
        JsonNode body = docs.getBody();
        assertNotNull(body, "api-docs body");
        JsonNode paths = body.path("paths");
        assertTrue(paths.has(HEALTH_PATH), "health path documented");
        assertTrue(paths.has(LOGIN_PATH), "login path documented");
        assertTrue(paths.has(ME_PATH), "me path documented");
        assertTrue(paths.has(LOGOUT_PATH), "logout path documented");
        assertTrue(body.path("components").path("securitySchemes").has("bearerAuth"), "bearer scheme documented");

        ResponseEntity<String> docHtml = rest.getForEntity("/doc.html", String.class);
        assertEquals(200, docHtml.getStatusCode().value(), "knife4j doc.html status");
        assertTrue(docHtml.getBody() != null && !docHtml.getBody().isBlank(), "doc.html body present");
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private String adminUsername() {
        return LocalTestEnvironment.required("ADMIN_USERNAME");
    }

    private String adminPassword() {
        return LocalTestEnvironment.required("ADMIN_PASSWORD");
    }

    private int currentTokenVersion() {
        Integer version = jdbcTemplate.queryForObject(
                "SELECT token_version FROM admin_user WHERE username = ?", Integer.class, adminUsername());
        return version == null ? 0 : version;
    }

    private ResponseEntity<JsonNode> get(String path, String token, String sentRequestId) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        if (sentRequestId != null) {
            headers.set("X-Request-Id", sentRequestId);
        }
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
    }

    private ResponseEntity<JsonNode> getWithAuthorization(String path, String authorization) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.AUTHORIZATION, authorization);
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
    }

    private ResponseEntity<JsonNode> login(String username, String password, String sentRequestId) {
        return postJson(LOGIN_PATH, Map.of("username", username, "password", password), null, sentRequestId);
    }

    private String loginToken(String username, String password) {
        ResponseEntity<JsonNode> response = login(username, password, null);
        assertEquals(200, response.getStatusCode().value(), "login status");
        JsonNode body = response.getBody();
        assertNotNull(body, "login body");
        String token = body.path("accessToken").asText();
        assertFalse(token.isBlank(), "accessToken present");
        return token;
    }

    private ResponseEntity<JsonNode> postJson(String path, Object body, String token, String sentRequestId) {
        return postRaw(path, body, MediaType.APPLICATION_JSON, token, sentRequestId);
    }

    private ResponseEntity<JsonNode> postRaw(String path, Object body, MediaType mediaType,
                                             String token, String sentRequestId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(mediaType);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        if (sentRequestId != null) {
            headers.set("X-Request-Id", sentRequestId);
        }
        return rest.exchange(path, HttpMethod.POST, new HttpEntity<>(body, headers), JsonNode.class);
    }

    private static void assertError(ResponseEntity<JsonNode> response, int expectedStatus,
                                    String expectedCode, String sentRequestId) {
        assertEquals(expectedStatus, response.getStatusCode().value(), "error status");
        JsonNode body = response.getBody();
        assertNotNull(body, "error body");
        assertEquals(3, body.size(), "error field count");
        assertEquals(expectedCode, body.path("code").asText(), "error code");
        assertFalse(body.path("message").asText().isBlank(), "error message present");
        assertRequestId(response, sentRequestId);
        MediaType contentType = response.getHeaders().getContentType();
        assertTrue(contentType != null && MediaType.APPLICATION_JSON.isCompatibleWith(contentType),
                "error content type is JSON");
        assertNoCorsOrCookie(response);
    }

    private static void assertRequestId(ResponseEntity<?> response, String sentRequestId) {
        String headerValue = header(response, "X-Request-Id");
        assertNotNull(headerValue, "X-Request-Id header present");
        assertFalse(headerValue.isBlank(), "X-Request-Id header non-blank");
        if (sentRequestId != null) {
            assertNotEquals(sentRequestId, headerValue, "server generated request id");
        }
        if (response.getBody() instanceof JsonNode body && !body.isEmpty() && body.has("requestId")) {
            assertEquals(headerValue, body.path("requestId").asText(), "requestId matches X-Request-Id header");
        }
    }

    private static void assertNoCorsOrCookie(ResponseEntity<?> response) {
        assertNull(header(response, "Access-Control-Allow-Origin"), "no CORS header");
        assertNull(header(response, "Set-Cookie"), "no auth cookie");
    }

    private static String header(ResponseEntity<?> response, String name) {
        return response.getHeaders().getFirst(name);
    }
}
