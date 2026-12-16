package com.personalsite.blog.common.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Builds the DataSource directly from the contractual DB_URL / DB_USER / DB_PASSWORD variables.
 * This intentionally bypasses spring.datasource.* relaxed binding so ambient SPRING_DATASOURCE_*
 * variables on a developer machine can never redirect the application to another database.
 */
@Configuration
public class DataSourceConfig {

    @Bean
    public DataSource dataSource(
            @Value("${DB_URL}") String url,
            @Value("${DB_USER}") String username,
            @Value("${DB_PASSWORD}") String password) {
        if (url == null || url.isBlank() || username == null || username.isBlank()
                || password == null || password.isBlank()) {
            throw new IllegalStateException("DB_URL, DB_USER and DB_PASSWORD must be configured");
        }
        HikariConfig config = new HikariConfig();
        config.setPoolName("blog-server-pool");
        config.setDriverClassName("com.mysql.cj.jdbc.Driver");
        config.setJdbcUrl(url);
        config.setUsername(username);
        config.setPassword(password);
        config.setMaximumPoolSize(10);
        config.setMinimumIdle(2);
        config.setConnectionTimeout(3000);
        config.setValidationTimeout(2000);
        return new HikariDataSource(config);
    }
}
