package com.personalsite.blog.auth.service;

/**
 * Raised for any malformed, expired, wrongly signed or unsupported bearer token.
 * Deliberately carries no token content or cause details.
 */
public class InvalidTokenException extends RuntimeException {

    public InvalidTokenException() {
        super(null, null, false, false);
    }
}
