package com.teamwell.backend.examassignment;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneId;

import com.teamwell.backend.auth.LoginRequest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 검진일 신고(API-EMP-004) 테스트. MySQL이 필요하다.
 * 테스트마다 트랜잭션을 되돌리므로 바꾼 값은 남지 않는다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class ExamDateReportTest {

    private static final String BASE_URI = "/api/v1/employees/me/exam-assignments";
    private static final String SEED_PASSWORD = "teamwell-local-pass";
    private static final String EMPLOYEE1_EMAIL = "employee1@teamwell.test";
    private static final String EMPLOYEE2_EMAIL = "employee2@teamwell.test";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EntityManager entityManager;

    private String token;
    private long assignmentId;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        token = login(EMPLOYEE1_EMAIL);
        assignmentId = regularAssignmentId(EMPLOYEE1_EMAIL);
        today = LocalDate.now(ZoneId.of("Asia/Seoul"));
    }

    @Test
    @DisplayName("UT-BE-EMP-056 지난 날짜를 신고하면 날짜를 저장하고 수검 확인 대기로 바꾼다")
    void reportsPastDate() {
        String examinedOn = today.minusDays(3).toString();

        MvcTestResult result = report(assignmentId, examinedOn);

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = body(result).path("data");
        assertThat(data.path("assignmentId").asLong()).isEqualTo(assignmentId);
        assertThat(data.path("reportedExamOn").asString()).isEqualTo(examinedOn);
        assertThat(data.path("attendanceStatus").asString()).isEqualTo("PENDING_CONFIRMATION");
        assertStored(assignmentId, "PENDING_CONFIRMATION", examinedOn);
    }

    @Test
    @DisplayName("UT-BE-EMP-057 오늘은 신고할 수 있고 내일은 400 VALIDATION_FAILED다")
    void checksTodayBoundary() {
        assertError(report(assignmentId, today.plusDays(1).toString()), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertStored(assignmentId, "NOT_EXAMINED", null);

        assertThat(report(assignmentId, today.toString())).hasStatus(HttpStatus.OK);
        assertStored(assignmentId, "PENDING_CONFIRMATION", today.toString());
    }

    @Test
    @DisplayName("UT-BE-EMP-058 확인 대기 중에 다시 신고하면 날짜만 바뀌고, 같은 날짜를 또 보내도 성공한다")
    void updatesDateWhilePending() {
        String corrected = today.minusDays(1).toString();
        assertThat(report(assignmentId, today.minusDays(5).toString())).hasStatus(HttpStatus.OK);

        assertThat(report(assignmentId, corrected)).hasStatus(HttpStatus.OK);
        assertThat(report(assignmentId, corrected)).hasStatus(HttpStatus.OK);

        assertStored(assignmentId, "PENDING_CONFIRMATION", corrected);
    }

    @ParameterizedTest(name = "UT-BE-EMP-059 [{index}] {0}")
    @ValueSource(strings = {"COMPLETED", "EXCLUDED"})
    @DisplayName("UT-BE-EMP-059 이미 완료되었거나 제외된 일정은 409 INVALID_STATE이고 값이 바뀌지 않는다")
    void rejectsClosedAssignment(String status) {
        jdbc.update("UPDATE exam_assignments SET attendance_status = ?, completed_at = IF(? = 'COMPLETED', NOW(), NULL)"
                + " WHERE id = ?", status, status, assignmentId);

        assertError(report(assignmentId, today.toString()), HttpStatus.CONFLICT, "INVALID_STATE");

        assertStored(assignmentId, status, null);
    }

    @ParameterizedTest(name = "UT-BE-EMP-060 [{index}] {0}")
    @ValueSource(strings = {"{}", "{\"examinedOn\": null}", "{\"examinedOn\": \"\"}",
            "{\"examinedOn\": \"2026/12/15\"}", "{\"examinedOn\": \"2026-02-30\"}"})
    @DisplayName("UT-BE-EMP-060 날짜가 없거나 형식이 틀리면 400 VALIDATION_FAILED")
    void rejectsInvalidDate(String json) {
        assertError(patch(assignmentId, json, token), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertStored(assignmentId, "NOT_EXAMINED", null);
    }

    @Test
    @DisplayName("UT-BE-EMP-061 다른 사람의 일정과 없는 일정은 똑같이 404이고 다른 사람의 값은 바뀌지 않는다")
    void hidesOthers() {
        long othersId = regularAssignmentId(EMPLOYEE2_EMAIL);
        var before = stored(othersId);

        assertError(report(othersId, today.toString()), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
        assertError(report(999999999L, today.toString()), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");

        assertThat(stored(othersId)).isEqualTo(before);
    }

    @Test
    @DisplayName("UT-BE-EMP-062 로그인하지 않으면 401, 소속이 없거나 끝난 계정은 403이다")
    void requiresAffiliation() {
        String json = "{\"examinedOn\": \"" + today + "\"}";
        assertError(mvc.patch().uri(uri(assignmentId)).contentType(MediaType.APPLICATION_JSON).content(json)
                .exchange(), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertError(patch(assignmentId, json, login("operator@teamwell.test")), HttpStatus.FORBIDDEN, "FORBIDDEN");

        jdbc.update("UPDATE employees SET ended_at = NOW() WHERE work_email = ?", EMPLOYEE1_EMAIL);
        entityManager.flush();
        entityManager.clear();   // JdbcTemplate으로 바꾼 값을 JPA가 다시 읽게 한다
        assertError(patch(assignmentId, json, token), HttpStatus.FORBIDDEN, "FORBIDDEN");
        assertStored(assignmentId, "NOT_EXAMINED", null);
    }

    private record Stored(String status, String reportedExamOn) {
    }

    private Stored stored(long id) {
        return jdbc.queryForObject("SELECT attendance_status, reported_exam_on FROM exam_assignments WHERE id = ?",
                (rs, rowNum) -> new Stored(rs.getString(1), rs.getString(2)), id);
    }

    private void assertStored(long id, String status, String reportedExamOn) {
        assertThat(stored(id)).isEqualTo(new Stored(status, reportedExamOn));
    }

    private long regularAssignmentId(String email) {
        return jdbc.queryForObject("""
                SELECT a.id FROM exam_assignments a JOIN employees e ON e.id = a.employee_id
                WHERE e.work_email = ? AND a.exam_type = 'REGULAR'
                """, Long.class, email);
    }

    private String uri(long id) {
        return BASE_URI + "/" + id + "/reported-date";
    }

    private MvcTestResult report(long id, String examinedOn) {
        return patch(id, "{\"examinedOn\": \"" + examinedOn + "\"}", token);
    }

    private MvcTestResult patch(long id, String json, String accessToken) {
        return mvc.patch().uri(uri(id)).header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private String login(String email) {
        MvcTestResult result = mvc.post().uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-CSRF-Protection", "1")
                .content(objectMapper.writeValueAsString(new LoginRequest(email, SEED_PASSWORD)))
                .exchange();
        assertThat(result).hasStatus(HttpStatus.OK);
        return body(result).path("data").path("accessToken").asString();
    }

    private void assertError(MvcTestResult result, HttpStatus status, String code) {
        assertThat(result).hasStatus(status);
        assertThat(body(result).path("error").path("code").asString()).isEqualTo(code);
    }

    private JsonNode body(MvcTestResult result) {
        return objectMapper.readTree(result.getResponse().getContentAsByteArray());
    }
}
