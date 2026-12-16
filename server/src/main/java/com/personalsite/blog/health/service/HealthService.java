package com.personalsite.blog.health.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class HealthService {

    private static final Logger log = LoggerFactory.getLogger(HealthService.class);
    private static final String PROBE_SQL = "SELECT 1";

    private final JdbcTemplate jdbcTemplate;

    public HealthService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Runs a real database probe (SELECT 1). Only the exception type is logged so connection
     * details or credentials can never end up in the log.
     */
    public boolean isDatabaseUp() {
        try {
            Integer result = jdbcTemplate.queryForObject(PROBE_SQL, Integer.class);
            return result != null && result == 1;
        } catch (RuntimeException ex) {
            log.warn("Database health probe failed: {}", ex.getClass().getSimpleName());
            return false;
        }
    }
}
