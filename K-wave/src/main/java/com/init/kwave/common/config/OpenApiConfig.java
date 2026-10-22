package com.init.kwave.common.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    static final String BEARER_AUTH = "bearerAuth";
    private static final String IMPORT_PATHS = "/api/v1/import/**";

    // /swagger-ui 문서의 제목·설명과 로그인 토큰 입력(Authorize) 방식을 정한다
    @Bean
    public OpenAPI kwaveOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("K-Wave API")
                        .version("v1")
                        .description("K-Video · K-Pop · K-Food 통합 큐레이션 API. "
                                + "로그인이 필요한 API 는 Authorize 에 액세스 토큰을 넣고 호출한다."))
                .components(new Components().addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")));
    }

    // 문서에 실을 경로를 정한다. 적재(import) API 는 잠그기 전까지 운영 문서에 드러나지 않게 뺀다
    @Bean
    public GroupedOpenApi publicApi() {
        return GroupedOpenApi.builder()
                .group("public")
                .pathsToMatch("/api/**")
                .pathsToExclude(IMPORT_PATHS)
                .build();
    }
}
