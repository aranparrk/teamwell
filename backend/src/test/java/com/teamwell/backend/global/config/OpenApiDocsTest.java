package com.teamwell.backend.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * Swagger가 켜져 있는지 확인한다. 앱 전체를 띄우므로 MySQL이 필요하다(로컬은 docker compose, CI는 서비스 컨테이너).
 */
@SpringBootTest
@AutoConfigureMockMvc
class OpenApiDocsTest {

    @Autowired
    private MockMvcTester mvc;

    @Test
    @DisplayName("API 문서(/v3/api-docs)가 열린다")
    void apiDocsAreServed() {
        assertThat(mvc.get().uri("/v3/api-docs"))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.info.title").isEqualTo("TeamWell API");
    }

    @Test
    @DisplayName("Swagger UI 화면이 열린다")
    void swaggerUiIsServed() {
        assertThat(mvc.get().uri("/swagger-ui/index.html"))
                .hasStatus(HttpStatus.OK);
    }
}
