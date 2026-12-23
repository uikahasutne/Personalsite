package com.personalsite.blog.auth.service;

import com.personalsite.blog.auth.config.BootstrapProperties;
import com.personalsite.blog.auth.domain.AdminUser;
import com.personalsite.blog.auth.mapper.AdminUserMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AdminBootstrapRunnerTest {

    @Test
    void failsOnEmptyTableWhenEnvironmentCredentialsAreMissing() {
        AdminUserMapper mapper = mock(AdminUserMapper.class);
        when(mapper.countAll()).thenReturn(0L);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        BootstrapProperties properties = new BootstrapProperties();
        AdminBootstrapRunner runner = new AdminBootstrapRunner(mapper, encoder, properties);

        assertThrows(IllegalStateException.class, () -> runner.run(new DefaultApplicationArguments()),
                "no default password may be used");
        verify(mapper, never()).insert(any(AdminUser.class));
        verifyNoInteractions(encoder);
    }

    @Test
    void skipsWhenAdminUserAlreadyExistsEvenWithoutEnvironmentCredentials() {
        AdminUserMapper mapper = mock(AdminUserMapper.class);
        when(mapper.countAll()).thenReturn(1L);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        BootstrapProperties properties = new BootstrapProperties();
        AdminBootstrapRunner runner = new AdminBootstrapRunner(mapper, encoder, properties);

        runner.run(new DefaultApplicationArguments());

        verify(mapper, never()).insert(any(AdminUser.class));
        verifyNoInteractions(encoder);
    }

    @Test
    void rejectsShortOrUsernameBasedPasswordsWhenCreatingFirstAdmin() {
        AdminUserMapper mapper = mock(AdminUserMapper.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        BootstrapProperties properties = new BootstrapProperties();
        properties.setUsername("long-admin-username");
        AdminBootstrapRunner runner = new AdminBootstrapRunner(mapper, encoder, properties);

        properties.setPassword("🔐".repeat(14));
        assertThrows(IllegalStateException.class, () -> runner.run(new DefaultApplicationArguments()));
        properties.setPassword("LONG-ADMIN-USERNAME");
        assertThrows(IllegalStateException.class, () -> runner.run(new DefaultApplicationArguments()));

        verify(mapper, never()).insert(any(AdminUser.class));
        verifyNoInteractions(encoder);
    }

    @Test
    void insertsFirstAdminWithBcryptHashFromEnvironment() {
        AdminUserMapper mapper = mock(AdminUserMapper.class);
        when(mapper.countAll()).thenReturn(0L);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(encoder.encode(anyString())).thenReturn("$2a$10$test-encoded-hash");
        BootstrapProperties properties = new BootstrapProperties();
        properties.setUsername("admin-test");
        properties.setPassword("env-provided-password");
        AdminBootstrapRunner runner = new AdminBootstrapRunner(mapper, encoder, properties);

        runner.run(new DefaultApplicationArguments());

        ArgumentCaptor<AdminUser> captor = ArgumentCaptor.forClass(AdminUser.class);
        verify(mapper).insert(captor.capture());
        AdminUser inserted = captor.getValue();
        assertEquals("admin-test", inserted.getUsername(), "username from environment");
        assertEquals("$2a$10$test-encoded-hash", inserted.getPasswordHash(), "hashed password stored");
        assertTrue(Boolean.TRUE.equals(inserted.getEnabled()), "enabled by default");
        assertEquals(0, inserted.getTokenVersion(), "token version starts at 0");
        assertNotNull(inserted.getCreatedAt(), "created_at set");
        assertNotNull(inserted.getUpdatedAt(), "updated_at set");
    }
}
