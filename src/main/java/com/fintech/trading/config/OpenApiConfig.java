package com.fintech.trading.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI tradingOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("HFT Trading Engine API - WebFlux Reactive")
                        .description("High-frequency trading simulation with reactive streams (R2DBC, Project Reactor).")
                        .version("2.0"));
    }
}
