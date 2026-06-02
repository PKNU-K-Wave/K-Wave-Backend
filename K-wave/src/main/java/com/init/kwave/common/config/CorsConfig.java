package com.init.kwave.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 교차 출처 요청(CORS) 허용 설정.
 * 프론트엔드가 백엔드와 다른 출처(포트/도메인)에서 API를 호출할 수 있게 허용한다.
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    // /api 이하 경로에 대해 프론트 개발 서버의 교차 출처 요청을 허용한다
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                // 배포 시 운영 프론트 도메인을 여기에 추가한다
                .allowedOrigins("http://localhost:3000", "http://localhost:5173")
                .allowedMethods("GET")
                .allowedHeaders("*")
                .maxAge(3600);
    }
}
