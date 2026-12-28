package com.stockpulse.common.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearerAuth";

    /**
     * Declares bearer-token authentication for all operations, which adds the
     * "Authorize" button to Swagger UI. Public endpoints opt out individually.
     */
    @Bean
    public OpenAPI stockPulseOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("StockPulse API")
                        .version("v1")
                        .description("""
                                Research and analysis API for Indian equities. \
                                All outputs are research aids based on historical data and technical analysis; \
                                they are not investment advice and do not guarantee any return."""))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Access token returned by /api/v1/auth/login")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }
}
