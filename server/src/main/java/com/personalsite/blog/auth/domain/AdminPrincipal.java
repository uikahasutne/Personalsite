package com.personalsite.blog.auth.domain;

/**
 * Authenticated administrator resolved from a verified, non-revoked JWT.
 */
public record AdminPrincipal(Long id, String username, String role, int tokenVersion) {
}
