package com.teamwell.backend.examassignment;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamwell.backend.auth.LoginRequest;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 실제 MySQL에서 기업 검진 대상 목록을 조회한다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class CorpExamAssignmentListIntegrationTest {

    private static final String COMPANY_ADMIN_EMAIL = "hr@teamwell.test";
    private static final String SEED_PASSWORD = "teamwell-local-pass";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    private String companyAdminToken;
    private long companyId;
    private int examYear;

    @BeforeEach
    void setUp() {
        MvcTestResult login = mvc.post().uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-CSRF-Protection", "1")
                .content(objectMapper.writeValueAsString(new LoginRequest(COMPANY_ADMIN_EMAIL, SEED_PASSWORD)))
                .exchange();
        assertThat(login).hasStatus(HttpStatus.OK);
        companyAdminToken = objectMapper.readTree(login.getResponse().getContentAsByteArray())
                .path("data").path("accessToken").asString();
        companyId = jdbc.queryForObject("""
                SELECT e.company_id FROM accounts a
                JOIN employees e ON e.id = a.employee_id
                WHERE a.email = ?
                """, Long.class, COMPANY_ADMIN_EMAIL);
        Long assignmentYear = jdbc.queryForObject("""
                SELECT a.exam_year FROM exam_assignments a
                JOIN employees e ON e.id = a.employee_id
                WHERE e.company_id = ? AND e.ended_at IS NULL AND a.exam_type = 'REGULAR'
                ORDER BY a.id LIMIT 1
                """, Long.class, companyId);
        examYear = assignmentYear == null ? LocalDate.now().getYear() : assignmentYear.intValue();
    }

    @Test
    @DisplayName("UT-BE-CORP-069 MySQL에서 검진 대상 목록을 읽기 전용 조회한다")
    void readsAssignmentListInReadOnlyTransaction() {
        MvcTestResult result = mvc.get().uri("/api/v1/exam-assignments?examYear=" + examYear)
                .header("Authorization", "Bearer " + companyAdminToken)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("data");
        assertThat(data.path("page").asInt()).isZero();
        assertThat(data.path("items").isArray()).isTrue();
        if (!data.path("items").isEmpty()) {
            JsonNode item = data.path("items").get(0);
            assertThat(item.path("examYear").asInt()).isEqualTo(examYear);
            assertThat(item.path("employeeName").asString()).isNotBlank();
            assertThat(item.has("name")).isFalse();
            assertThat(item.path("examType").asString()).isEqualTo("REGULAR");
            assertThat(item.has("reportedExamOn")).isTrue();
            assertThat(item.has("completedAt")).isTrue();
            assertThat(item.path("reviewStatus").asString()).isEqualTo("NOT_SUBMITTED");
        }
    }

    @Test
    @DisplayName("UT-BE-CORP-071 대상 지정 응답은 201과 요청 대상 수를 반환한다")
    void assignsTargetsWithCreatedStatusAndRequestedCount() {
        Long employeeId = jdbc.queryForObject("""
                SELECT a.employee_id FROM exam_assignments a
                JOIN employees e ON e.id = a.employee_id
                WHERE e.company_id = ? AND e.ended_at IS NULL AND a.exam_year = ?
                  AND a.exam_type = 'REGULAR' AND a.round_no = 1
                ORDER BY a.id LIMIT 1
                """, Long.class, companyId, examYear);
        String request = """
                {"examYear": %d, "dueOn": "%d-12-31", "employeeIds": [%d]}
                """.formatted(examYear, examYear, employeeId);

        MvcTestResult result = mvc.post().uri("/api/v1/exam-assignments")
                .header("Authorization", "Bearer " + companyAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(request)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.CREATED);
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("data");
        assertThat(data.path("requestedCount").asInt()).isEqualTo(1);
        assertThat(data.path("createdCount").asInt()).isZero();
        assertThat(data.path("skippedCount").asInt()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-CORP-070 마감일 변경에 null을 보내면 요청을 거절한다")
    void rejectsNullDueDate() {
        Long assignmentId = jdbc.queryForObject("""
                SELECT a.id FROM exam_assignments a
                JOIN employees e ON e.id = a.employee_id
                WHERE e.company_id = ? AND e.ended_at IS NULL AND a.exam_year = ?
                  AND a.exam_type = 'REGULAR' AND a.round_no = 1
                ORDER BY a.id LIMIT 1
                """, Long.class, companyId, examYear);

        MvcTestResult result = mvc.patch().uri("/api/v1/exam-assignments/" + assignmentId)
                .header("Authorization", "Bearer " + companyAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"dueOn\":null}")
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        JsonNode error = objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("error");
        assertThat(error.path("code").asString()).isEqualTo("VALIDATION_FAILED");
    }
}
