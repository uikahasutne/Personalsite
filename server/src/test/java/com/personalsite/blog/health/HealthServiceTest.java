package com.personalsite.blog.health;

import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.health.controller.HealthController;
import com.personalsite.blog.health.dto.HealthResponse;
import com.personalsite.blog.health.service.HealthService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HealthServiceTest {

    @Test
    void probeReturnsTrueWhenDatabaseAnswers() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForObject("SELECT 1", Integer.class)).thenReturn(1);
        assertTrue(new HealthService(jdbcTemplate).isDatabaseUp(), "probe succeeds");
    }

    @Test
    void probeReturnsFalseWhenDatabaseFails() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForObject("SELECT 1", Integer.class))
                .thenThrow(new DataAccessResourceFailureException("database unavailable"));
        assertFalse(new HealthService(jdbcTemplate).isDatabaseUp(), "probe fails");
    }

    @Test
    void controllerReturnsUpWhenProbeSucceeds() {
        HealthService service = mock(HealthService.class);
        when(service.isDatabaseUp()).thenReturn(true);
        assertEquals(new HealthResponse("UP"), new HealthController(service).health(), "health body");
    }

    @Test
    void controllerReturnsServiceUnavailableWhenProbeFails() {
        HealthService service = mock(HealthService.class);
        when(service.isDatabaseUp()).thenReturn(false);
        ApiException exception = assertThrows(ApiException.class, () -> new HealthController(service).health());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.getStatus(), "503 status");
        assertEquals("SERVICE_UNAVAILABLE", exception.getCode(), "503 code");
    }
}
