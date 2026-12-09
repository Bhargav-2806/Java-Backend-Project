package com.walletforge.walletbackend.shared.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * springdoc generates the OpenAPI document from the controllers/DTOs automatically; this bean only
 * sets the title/description shown at the top of Swagger UI (http://localhost:8080/swagger-ui.html).
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI walletBackendOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Digital Wallet and Fund Transfer Backend")
                .description("See docs/api/api-contract.md in the repository for the full contract.")
                .version("v1"));
    }
}
