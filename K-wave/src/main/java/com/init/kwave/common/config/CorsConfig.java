package com.init.kwave.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class CorsConfig implements WebMvcConfigurer {
    @Value("${KWAVE_ALLOWED_ORIGINS:http://localhost:3000,http://localhost:5173,http://127.0.0.1:3000,http://127.0.0.1:5173}")
    private String origins;

    // /api 이하 경로에 대해 프론트 개발 서버의 교차 출처 요청을 허용한다
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        String[] allowed = java.util.Arrays.stream(origins.split(",")).map(String::trim).filter(s -> !s.isBlank()).toArray(String[]::new);
        registry.addMapping("/api/v1/chat").allowedOrigins(allowed)
                .allowedMethods("POST", "OPTIONS").allowedHeaders("Content-Type").maxAge(3600);
        registry.addMapping("/api/v1/auth/**").allowedOrigins(allowed)
                .allowedMethods("GET", "POST", "PATCH", "OPTIONS").allowedHeaders("*").maxAge(3600);
        registry.addMapping("/api/**")
                // 배포 시 운영 프론트 도메인을 여기에 추가
                .allowedOrigins(allowed)
                .allowedMethods("GET", "OPTIONS")
                .allowedHeaders("*")
                .maxAge(3600);
    }
}
