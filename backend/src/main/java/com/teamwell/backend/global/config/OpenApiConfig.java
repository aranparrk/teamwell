package com.teamwell.backend.global.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger UI 기본 정보. 로그인 토큰은 Authorization: Bearer 헤더(AUTH 결정)로 보내므로
 * Swagger 화면 오른쪽 위 Authorize 버튼에 토큰을 넣으면 모든 요청에 붙는다.
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER_AUTH = "bearerAuth";

    @Bean
    public OpenAPI teamWellOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("TeamWell API")
                        .description("AI 기반 근로자 건강검진 사후관리 업무 지원 서비스 API")
                        .version("v1"))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
    }
}
