package com.teamwell.backend.examsubmission;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 제출 이력(API-EMP-006)과 제출 상태(API-EMP-007) 테스트. MySQL이 필요하다.
 * 테스트마다 트랜잭션을 되돌리므로 넣은 가짜 데이터는 남지 않는다(COM-08).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class MyExamSubmissionHistoryTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    private ExamSubmissionTestSupport support;
    private String token;
    private long accountId;
    private long reviewerId;
    private long assignmentId;

    @BeforeEach
    void setUp() {
        support = new ExamSubmissionTestSupport(mvc, jdbc, objectMapper);
        token = support.login(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        accountId = support.accountIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        reviewerId = support.accountIdByEmail(ExamSubmissionTestSupport.HEALTH_EMAIL);
        jdbc.update("INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no) "
                + "VALUES (?, 1903, 'ADDITIONAL', 1)",
                support.employeeIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL));
        assignmentId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    @Test
    @DisplayName("UT-BE-EMP-027 두 번 낸 건은 최신순 2건과 제출별 상태를 준다")
    void listsNewestFirst() {
        long first = insert("2026-01-02 01:00:00", "SUCCEEDED");
        support.insertReview(first, reviewerId, "REJECTED", "예시 사유");
        long second = insert("2026-01-03 01:00:00", "PENDING");

        JsonNode data = data(get(history(""), token));

        assertThat(data.path("totalCount").asLong()).isEqualTo(2);
        assertThat(data.path("items").get(0).path("submissionId").asLong()).isEqualTo(second);
        assertThat(data.path("items").get(0).path("reviewStatus").asString()).isEqualTo("EXTRACTING");
        assertThat(data.path("items").get(1).path("submissionId").asLong()).isEqualTo(first);
        assertThat(data.path("items").get(1).path("reviewStatus").asString()).isEqualTo("REJECTED");
        assertThat(data.path("items").get(1).path("submittedAt").asString()).isEqualTo("2026-01-02T01:00:00Z");
    }

    @Test
    @DisplayName("UT-BE-EMP-028 제출이 없으면 빈 목록, 파일명 검색과 size 범위를 지킨다")
    void searchesAndChecksRange() {
        assertThat(data(get(history(""), token)).path("items").size()).isZero();
        insert("2026-01-02 01:00:00", "PENDING");

        assertThat(data(get(history("?keyword=결과지&size=100"), token)).path("totalCount").asLong()).isEqualTo(1);
        assertThat(data(get(history("?keyword=없는이름"), token)).path("totalCount").asLong()).isZero();
        assertError(get(history("?size=101"), token), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertError(get(history("?sort=originalFilename"), token), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
    }

    @ParameterizedTest(name = "UT-BE-EMP-029 [{index}] {0} {1}")
    @CsvSource({"PENDING,,EXTRACTING,,", "FAILED,,PENDING_REVIEW,,", "SUCCEEDED,,PENDING_REVIEW,,",
            "SUCCEEDED,APPROVED,APPROVED,APPROVED,", "SUCCEEDED,REJECTED,REJECTED,REJECTED,예시 사유",
            "SUCCEEDED,APPROVAL_REVOKED,PENDING_REVIEW,APPROVAL_REVOKED,예시 사유"})
    @DisplayName("UT-BE-EMP-029 상태·마지막 처리·사유를 검수 이력에 맞게 준다")
    void reportsStatus(String extraction, String action, String status, String lastAction, String reason) {
        long id = insert("2026-01-02 01:00:00", extraction);
        if (action != null) {
            support.insertReview(id, reviewerId, action, "예시 사유");
        }

        JsonNode review = data(get(status(id), token)).path("review");

        assertThat(review.path("status").asString()).isEqualTo(status);
        assertThat(textOf(review.path("lastAction"))).isEqualTo(lastAction);
        assertThat(textOf(review.path("reason"))).isEqualTo(reason);
        assertThat(review.path("reviewedAt").isNull()).isEqualTo(action == null);
    }

    @Test
    @DisplayName("UT-BE-EMP-030 다른 사람 것과 없는 것은 404, 로그인하지 않으면 401")
    void hidesOthers() {
        long id = insert("2026-01-02 01:00:00", "PENDING");
        String other = support.login("employee2@teamwell.test");

        assertError(get(history(""), other), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
        assertError(get(status(id), other), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
        assertError(get(status(999_999_999L), token), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
        assertError(get(status(id), null), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
    }

    private static String textOf(JsonNode node) {
        return node.isNull() ? null : node.asString();
    }

    private long insert(String submittedAt, String extractionStatus) {
        return support.insertSubmission(assignmentId, accountId, submittedAt, extractionStatus, null, "fake.pdf");
    }

    private String history(String query) {
        return "/api/v1/employees/me/exam-assignments/" + assignmentId + "/submissions" + query;
    }

    private static String status(long submissionId) {
        return "/api/v1/employees/me/submissions/" + submissionId + "/status";
    }

    private MvcTestResult get(String uri, String accessToken) {
        var request = mvc.get().uri(uri);
        if (accessToken != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        }
        return request.exchange();
    }

    private JsonNode body(MvcTestResult result) {
        return objectMapper.readTree(result.getResponse().getContentAsByteArray());
    }

    private JsonNode data(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.OK);
        return body(result).path("data");
    }

    private void assertError(MvcTestResult result, HttpStatus expected, String code) {
        assertThat(result).hasStatus(expected);
        assertThat(body(result).path("error").path("code").asString()).isEqualTo(code);
    }
}
