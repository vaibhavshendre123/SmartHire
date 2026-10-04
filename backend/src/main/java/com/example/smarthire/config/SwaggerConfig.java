package com.example.smarthire.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SwaggerConfig {

    @Bean
    public SwaggerUiCustomizer customizeOpenApi() {
        return (springdoc) -> {};
    }

    @FunctionalInterface
    interface SwaggerUiCustomizer {
        void customize(String springdoc);
    }
}