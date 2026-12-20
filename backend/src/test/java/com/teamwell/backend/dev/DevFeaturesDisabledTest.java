package com.teamwell.backend.dev;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * 프로필이 없을 때(배포 서버와 같은 조건) 개발용 시드와 개발용 토큰이 꺼져 있는지 확인한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class DevFeaturesDisabledTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ApplicationContext context;

    @Value("${spring.flyway.locations:classpath:db/migration}")
    private String flywayLocations;

    @Test
    @DisplayName("UT-BE-COMMON-007 local이 아니면 개발용 토큰 API가 없고 로그인 없이 부르면 401이다")
    void devTokenIsDisabled() {
        assertThat(context.getBeanNamesForType(DevTokenController.class)).isEmpty();
        assertThat(context.getBeanNamesForType(DevTokenService.class)).isEmpty();

        assertThat(mvc.post().uri("/api/v1/dev/tokens")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "health@teamwell.test"}
                        """))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("UT-BE-COMMON-008 local이 아니면 Flyway가 시드 폴더(db/seed-local)를 읽지 않는다")
    void seedIsDisabled() {
        assertThat(flywayLocations).doesNotContain("seed-local");
    }
}
