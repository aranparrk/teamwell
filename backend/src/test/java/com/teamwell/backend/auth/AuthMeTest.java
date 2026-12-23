package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * 내 정보(API-AUTH-007) 테스트. local 시드 계정(이름·전화·기업 모두 가짜 값)으로 로그인한 뒤 조회한다.
 * 앱 전체를 띄우고 Flyway 시드를 쓰므로 MySQL이 필요하다. 클래스 전체 @Transactional로 테스트가 바꾼 데이터를 되돌린다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class AuthMeTest {

    private static final String SEED_PASSWORD = "teamwell-local-pass";
    private static final String ME_PATH = "/api/v1/auth/me";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("UT-BE-AUTH-027 임직원은 본인 이메일·역할과 현재 소속 명부(이름·기업명·휴대전화)를 받고 비밀번호 해시 같은 값은 받지 않는다")
    void employeeGetsOwnProfile() throws Exception {
        MvcTestResult result = me(loginAndGetAccessToken("employee1@teamwell.test"));

        assertThat(result).hasStatus(HttpStatus.OK).bodyJson().isLenientlyEqualTo("""
                {"data": {
                  "email": "employee1@teamwell.test",
                  "role": "EMPLOYEE",
                  "name": "테스트직원일",
                  "companyName": "테스트기업(가짜)",
                  "phoneNumber": "01000000003",
                  "googleLinked": false,
                  "passwordConfigured": true,
                  "emailVerified": true
                }}
                """);
        String body = result.getResponse().getContentAsString();
        assertThat(body).doesNotContain("passwordHash", "googleSubject", "tokenHash", "argon2");
    }

    @Test
    @DisplayName("UT-BE-AUTH-028 운영자는 소속 관련 값(companyId·employeeId·name·companyName·phoneNumber)이 null이다")
    void operatorHasNoAffiliation() {
        assertThat(me(loginAndGetAccessToken("operator@teamwell.test")))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"data": {
                          "email": "operator@teamwell.test",
                          "role": "OPERATOR",
                          "companyId": null,
                          "employeeId": null,
                          "name": null,
                          "companyName": null,
                          "phoneNumber": null
                        }}
                        """);
    }

    @Test
    @DisplayName("UT-BE-AUTH-029 로그아웃한 세션의 Access Token으로 부르면 401 AUTH_REQUIRED다")
    void revokedSessionIsRejected() {
        String accessToken = loginAndGetAccessToken("employee1@teamwell.test");
        mvc.post().uri("/api/v1/auth/logout")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .exchange();
        entityManager.flush();

        assertThat(me(accessToken)).hasStatus(HttpStatus.UNAUTHORIZED).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "AUTH_REQUIRED"}}
                """);
    }

    @Test
    @DisplayName("UT-BE-AUTH-030 로그인 뒤 퇴사로 소속이 끝나면 403이다")
    void endedEmployeeIsRejected() {
        String accessToken = loginAndGetAccessToken("employee2@teamwell.test");
        jdbcTemplate.update("UPDATE employees SET ended_at = NOW() WHERE work_email = ?", "employee2@teamwell.test");
        entityManager.flush();
        entityManager.clear();   // JdbcTemplate으로 바꾼 값을 JPA가 다시 읽게 한다

        assertThat(me(accessToken)).hasStatus(HttpStatus.FORBIDDEN).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "FORBIDDEN"}}
                """);
    }

    @Test
    @DisplayName("UT-BE-AUTH-031 토큰 없이 부르면 401 AUTH_REQUIRED다")
    void missingTokenIsRejected() {
        assertThat(mvc.get().uri(ME_PATH).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("UT-BE-AUTH-032 개발용 토큰(세션 없음)으로도 내 정보를 받고, 로그아웃은 204다")
    void devTokenWithoutSessionWorks() {
        MvcTestResult issued = mvc.post().uri("/api/v1/dev/tokens")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"hr@teamwell.test\"}")
                .exchange();
        String devToken = objectMapper.readTree(issued.getResponse().getContentAsByteArray())
                .path("accessToken").asString();

        assertThat(me(devToken)).hasStatus(HttpStatus.OK).bodyJson().isLenientlyEqualTo("""
                {"data": {"email": "hr@teamwell.test", "role": "COMPANY_ADMIN", "name": "테스트인사"}}
                """);
        assertThat(mvc.post().uri("/api/v1/auth/logout")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + devToken))
                .hasStatus(HttpStatus.NO_CONTENT);
    }

    private String loginAndGetAccessToken(String email) {
        MvcTestResult result = mvc.post().uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-CSRF-Protection", "1")
                .content(objectMapper.writeValueAsString(new LoginRequest(email, SEED_PASSWORD)))
                .exchange();
        assertThat(result).hasStatus(HttpStatus.OK);
        return objectMapper.readTree(result.getResponse().getContentAsByteArray())
                .path("data").path("accessToken").asString();
    }

    private MvcTestResult me(String accessToken) {
        return mvc.get().uri(ME_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken).exchange();
    }
}
