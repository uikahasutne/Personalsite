package com.personalsite.blog.auth.service;

import com.personalsite.blog.auth.config.BootstrapProperties;
import com.personalsite.blog.auth.domain.AdminUser;
import com.personalsite.blog.auth.mapper.AdminUserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Seeds the first administrator only when admin_user is empty. Credentials come exclusively
 * from ADMIN_USERNAME / ADMIN_PASSWORD; there is no default password. Values are never logged.
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);
    private static final int MIN_PASSWORD_LENGTH = 15;
    private static final int MAX_BCRYPT_PASSWORD_BYTES = 72;

    private final AdminUserMapper adminUserMapper;
    private final PasswordEncoder passwordEncoder;
    private final BootstrapProperties properties;

    public AdminBootstrapRunner(AdminUserMapper adminUserMapper, PasswordEncoder passwordEncoder,
                                BootstrapProperties properties) {
        this.adminUserMapper = adminUserMapper;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (adminUserMapper.countAll() > 0) {
            return;
        }
        String username = properties.getUsername();
        String password = properties.getPassword();
        if (username == null || username.isBlank()) {
            throw new IllegalStateException("ADMIN_USERNAME must be configured when admin_user is empty");
        }
        if (username.length() > 64) {
            throw new IllegalStateException("ADMIN_USERNAME must be at most 64 characters");
        }
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("ADMIN_PASSWORD must be configured when admin_user is empty");
        }
        if (password.codePointCount(0, password.length()) < MIN_PASSWORD_LENGTH || password.equalsIgnoreCase(username)) {
            throw new IllegalStateException("ADMIN_PASSWORD must have at least 15 characters and differ from ADMIN_USERNAME");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_PASSWORD_BYTES) {
            throw new IllegalStateException("ADMIN_PASSWORD must be at most 72 bytes for BCrypt");
        }
        LocalDateTime now = LocalDateTime.now(Clock.systemUTC());
        AdminUser admin = new AdminUser();
        admin.setUsername(username);
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setEnabled(Boolean.TRUE);
        admin.setTokenVersion(0);
        admin.setCreatedAt(now);
        admin.setUpdatedAt(now);
        try {
            adminUserMapper.insert(admin);
            log.info("Initialized first administrator from environment");
        } catch (DuplicateKeyException ex) {
            if (adminUserMapper.countAll() == 0) {
                throw ex;
            }
            log.info("Administrator was already initialized by another process");
        }
    }
}
