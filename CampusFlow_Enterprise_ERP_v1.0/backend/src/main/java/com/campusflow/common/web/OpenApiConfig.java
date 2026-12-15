package com.campusflow.common.web;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** OpenAPI metadata. Served at /v3/api-docs and /swagger-ui.html; exported to docs/api/openapi.json. */
@Configuration
public class OpenApiConfig {
    @Bean
    OpenAPI campusFlowOpenApi() {
        return new OpenAPI()
                .info(new Info().title("CampusFlow API").version("1.0.0")
                        .description("""
                                Multi-tenant education ERP API. Every endpoint except /api/v1/auth/login, /api/v1/public/** and \
                                payment webhooks needs a bearer access token from /api/v1/auth/login. Permissions and data scope \
                                (ALL, CAMPUS, DEPARTMENT, ASSIGNED, OWN, CHILDREN) are enforced on the server for every call; \
                                tenant isolation is enforced again in PostgreSQL by row-level security. Errors use RFC 9457 problem details."""))
                .components(new Components().addSecuritySchemes("bearer",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer"));
    }
}
