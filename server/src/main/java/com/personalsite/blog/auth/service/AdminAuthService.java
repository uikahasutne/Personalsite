package com.personalsite.blog.auth.service;

import com.personalsite.blog.auth.domain.AdminPrincipal;
import com.personalsite.blog.auth.domain.AdminUser;
import com.personalsite.blog.auth.dto.LoginRequest;
import com.personalsite.blog.auth.dto.LoginResponse;
import com.personalsite.blog.auth.mapper.AdminUserMapper;
import com.personalsite.blog.common.error.ApiException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;

@Service
public class AdminAuthService {

    private static final int MAX_BCRYPT_PASSWORD_BYTES = 72;

    private final AdminUserMapper adminUserMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final String dummyHash;

    public AdminAuthService(AdminUserMapper adminUserMapper, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.adminUserMapper = adminUserMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        // Used to keep response timing roughly uniform for unknown usernames.
        this.dummyHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String username = request.username();
        String password = request.password();
        if (username == null || username.isBlank() || username.length() > 64
                || password == null || password.isBlank()
                || password.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_PASSWORD_BYTES) {
            throw ApiException.validation();
        }
        AdminUser user = adminUserMapper.findByUsername(username);
        if (user == null) {
            passwordEncoder.matches(password, dummyHash);
            throw ApiException.invalidCredentials();
        }
        boolean passwordMatches = passwordEncoder.matches(password, user.getPasswordHash());
        if (!passwordMatches || !Boolean.TRUE.equals(user.getEnabled())) {
            throw ApiException.invalidCredentials();
        }
        JwtService.IssuedToken issued = jwtService.issue(user);
        return new LoginResponse(issued.token(), issued.expiresAt(), user.getUsername());
    }

    /**
     * Increments token_version inside a transaction, which revokes every outstanding token of
     * this account (including the one used for this request).
     */
    @Transactional
    public void logout(AdminPrincipal principal) {
        if (principal == null || principal.id() == null) {
            throw ApiException.unauthorized();
        }
        int updated = adminUserMapper.incrementTokenVersion(
                principal.id(), principal.tokenVersion(), LocalDateTime.now(Clock.systemUTC()));
        if (updated != 1) {
            throw ApiException.unauthorized();
        }
    }
}
