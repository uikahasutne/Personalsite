package com.personalsite.blog.common.openapi;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI description for local development only (app.openapi.enabled=true in the local
 * profile). Knife4j serves the UI at /doc.html and springdoc serves /v3/api-docs.
 */
@Configuration
@ConditionalOnProperty(prefix = "app.openapi", name = "enabled", havingValue = "true")
public class OpenApiConfig {

    @Bean
    public OpenAPI blogOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Personal Blog API")
                        .version("v1")
                        .description("个人博客后端接口（第一阶段：健康检查与管理员认证）"))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
