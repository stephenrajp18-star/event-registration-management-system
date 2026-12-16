package com.eventregistration.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 3 / Swagger UI configuration with Bearer JWT authentication support.
 */
@Configuration
public class OpenApiConfig {

    public static final String BEARER_SCHEME_NAME = "bearerAuth";

    @Bean
    public OpenAPI eventRegistrationOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Event Registration Management System API")
                        .version("1.0.0")
                        .description("RESTful backend API for event discovery, concurrency-safe event registration, "
                                + "real-time capacity enforcement, and organizer event management.")
                        .contact(new Contact().name("Event Registration Platform")))
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME_NAME, new SecurityScheme()
                                .name(BEARER_SCHEME_NAME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Provide the JWT access token returned by /api/auth/login or /api/auth/register")));
    }
}
