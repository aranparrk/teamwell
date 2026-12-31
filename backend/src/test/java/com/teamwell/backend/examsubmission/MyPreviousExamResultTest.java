package com.teamwell.backend.examsubmission;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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
 * 이전 직장 검진 결과 목록(API-EMP-010) 테스트. MySQL이 필요하다.
 * 테스트마다 트랜잭션을 되돌리므로 넣은 가짜 데이터는 남지 않는다(COM-08).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class MyPreviousExamResultTest {

    private static final String URI = "/api/v1/employees/me/previous-exam-results";
    private static final String ENDED_AT = "2025-06-30 09:00:00";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EntityManager entityManager;

    private ExamSubmissionTestSupport support;
    private String token;
    private long accountId;
    private long employeeId;
    private long reviewerId;

    @BeforeEach
    void setUp() {
        support = new ExamSubmissionTestSupport(mvc, jdbc, objectMapper);
        token = support.login(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        accountId = support.accountIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        employeeId = support.employeeIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        reviewerId = support.accountIdByEmail(ExamSubmissionTestSupport.HEALTH_EMAIL);
    }

    @Test
    @DisplayName("UT-BE-EMP-078 이직해서 새 회사에 연결된 계정은 이전 직장의 승인된 결과를 본다")
    void listsPreviousCompanyResults() {
        long assignmentId = support.insertOtherCompanyAssignment(1903);
        long id = insertResult(assignmentId, "1903-05-01", "APPROVED");
        support.insertJudgment(id, "NORMAL_A");
        support.insertJudgment(id, "UNDER_TREATMENT");
        // 소속 이력에 내 계정이 연결되기 전에는 다른 사람의 결과다.
        assertThat(data(get(URI, token)).path("totalCount").asLong()).isZero();
        long previousEmployeeId = leaveCompany(assignmentId, accountId);

        JsonNode data = data(get(URI, token));

        assertThat(data.path("totalCount").asLong()).isEqualTo(1);
        JsonNode item = data.path("items").get(0);
        assertThat(item.path("submissionId").asLong()).isEqualTo(id);
        assertThat(item.path("companyName").asString()).isEqualTo("다른기업(가짜)");
        assertThat(item.path("employmentEndedAt").asString()).isEqualTo("2025-06-30T09:00:00Z");
        assertThat(item.path("examYear").asInt()).isEqualTo(1903);
        assertThat(item.path("examinedOn").asString()).isEqualTo("1903-05-01");
        assertThat(item.path("judgments").get(0).asString()).isEqualTo("NORMAL_A");
        assertThat(item.path("judgments").get(1).asString()).isEqualTo("UNDER_TREATMENT");
        // 열람 기록은 지금 회사가 아니라 검진 당시 회사로 남는다.
        Map<String, Object> log = jdbc.queryForMap("SELECT company_id, actor_account_id, subject_employee_id "
                + "FROM health_data_access_logs WHERE exam_submission_id = ? AND access_type = 'VIEW_RESULT'", id);
        assertThat(log).containsEntry("company_id", companyIdOf(previousEmployeeId))
                .containsEntry("actor_account_id", accountId)
                .containsEntry("subject_employee_id", previousEmployeeId);
    }

    @Test
    @DisplayName("UT-BE-EMP-079 이전 직장이 없으면 빈 목록을 준다")
    void givesEmptyList() {
        // 현재 직장의 결과는 이 목록에 나오지 않는다.
        long current = insertResult(support.regularAssignmentId(employeeId), "2026-11-20", "APPROVED");

        JsonNode data = data(get(URI, token));

        assertThat(data.path("items").size()).isZero();
        assertThat(data.path("totalCount").asLong()).isZero();
        assertThat(data.path("totalPages").asInt()).isZero();
        assertThat(support.accessLogCount(current, "VIEW_RESULT")).isZero();
    }

    @Test
    @DisplayName("UT-BE-EMP-080 소속이 해제된 계정은 이전 검진 기록을 볼 수 없다")
    void rejectsWithoutAffiliation() {
        long assignmentId = support.insertOtherCompanyAssignment(1903);
        long id = insertResult(assignmentId, "1903-05-01", "APPROVED");
        leaveCompany(assignmentId, accountId);

        assertError(get(URI, null), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertError(get(URI, support.login("operator@teamwell.test")), HttpStatus.FORBIDDEN, "FORBIDDEN");

        // 앞 요청이 읽어 둔 정보가 남아 있으면 바뀐 소속이 보이지 않으므로 비우고 다시 읽게 한다.
        jdbc.update("UPDATE accounts SET employee_id = NULL WHERE id = ?", accountId);
        entityManager.clear();
        assertError(get(URI, token), HttpStatus.FORBIDDEN, "FORBIDDEN");
        assertThat(support.accessLogCount(id, "VIEW_RESULT")).isZero();
    }

    @Test
    @DisplayName("UT-BE-EMP-081 새 회사 담당자에게는 이전 직장 기록이 보이지 않는다")
    void hidesFromNewCompany() {
        long assignmentId = support.insertOtherCompanyAssignment(1903);
        long id = insertResult(assignmentId, "1903-05-01", "APPROVED");
        leaveCompany(assignmentId, accountId);
        String healthManager = support.login(ExamSubmissionTestSupport.HEALTH_EMAIL);

        assertThat(data(get(URI, healthManager)).path("totalCount").asLong()).isZero();
        assertThat(data(get("/api/v1/exam-submissions?examYear=1903", healthManager)).path("totalCount").asLong())
                .isZero();
        assertError(get("/api/v1/exam-submissions/" + id, healthManager), HttpStatus.NOT_FOUND,
                "RESOURCE_NOT_FOUND");
        assertThat(support.accessLogCount(id, "VIEW_RESULT")).isZero();
    }

    @Test
    @DisplayName("UT-BE-EMP-088 승인된 결과만 회사명 검색·정렬·쪽 나누기에 맞게 주고 보여 준 결과만 열람 기록을 남긴다")
    void searchesAndPages() {
        long assignmentId = support.insertOtherCompanyAssignment(1903);
        long previousEmployeeId = leaveCompany(assignmentId, accountId);
        long older = insertResult(assignmentId, "1903-05-01", "APPROVED");
        long newer = insertResult(insertAdditionalAssignment(previousEmployeeId, 1), "1903-06-01", "APPROVED");
        insertResult(insertAdditionalAssignment(previousEmployeeId, 2), "1903-07-01", "APPROVED", "APPROVAL_REVOKED");
        insertResult(insertAdditionalAssignment(previousEmployeeId, 3), "1903-08-01", "REJECTED");
        insertResult(insertAdditionalAssignment(previousEmployeeId, 4), "1903-09-01");

        JsonNode first = data(get(URI + "?size=1&keyword=다른기업", token));

        assertThat(first.path("totalCount").asLong()).isEqualTo(2);
        assertThat(first.path("totalPages").asInt()).isEqualTo(2);
        assertThat(first.path("items").get(0).path("submissionId").asLong()).isEqualTo(newer);
        assertThat(support.accessLogCount(newer, "VIEW_RESULT")).isEqualTo(1);
        assertThat(support.accessLogCount(older, "VIEW_RESULT")).isZero();

        JsonNode ascending = data(get(URI + "?size=1&sort=examinedOn,asc", token));
        assertThat(ascending.path("items").get(0).path("submissionId").asLong()).isEqualTo(older);
        assertThat(data(get(URI + "?sort=examYear", token)).path("items").size()).isEqualTo(2);
        assertThat(data(get(URI + "?keyword=없는회사", token)).path("totalCount").asLong()).isZero();

        for (String query : new String[] {"page=-1", "size=0", "size=101", "sort=companyName"}) {
            assertError(get(URI + "?" + query, token), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        }
    }

    /** 검진 건에 결과지를 한 장 내고, 검수 처리를 순서대로 쌓는다. */
    private long insertResult(long assignmentId, String examinedOn, String... actions) {
        long id = support.insertSubmission(assignmentId, accountId, "2026-01-02 01:00:00", "SUCCEEDED", examinedOn,
                "fake.pdf");
        for (String action : actions) {
            support.insertReview(id, reviewerId, action, "APPROVED".equals(action) ? null : "예시 사유");
        }
        return id;
    }

    private long insertAdditionalAssignment(long previousEmployeeId, int roundNo) {
        jdbc.update("INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no) "
                + "VALUES (?, 1903, 'ADDITIONAL', ?)", previousEmployeeId, roundNo);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    /** 검진 건의 직원을 퇴사 처리하고, 그 소속 이력을 계정에 연결한다. 이전 직장의 직원 ID를 돌려준다. */
    private long leaveCompany(long assignmentId, long ownerAccountId) {
        long previousEmployeeId = jdbc.queryForObject("SELECT employee_id FROM exam_assignments WHERE id = ?",
                Long.class, assignmentId);
        jdbc.update("UPDATE employees SET ended_at = ? WHERE id = ?", ENDED_AT, previousEmployeeId);
        jdbc.update("INSERT INTO employee_affiliation_history (employee_id, account_id, ended_at) VALUES (?, ?, ?)",
                previousEmployeeId, ownerAccountId, ENDED_AT);
        return previousEmployeeId;
    }

    private long companyIdOf(long targetEmployeeId) {
        return jdbc.queryForObject("SELECT company_id FROM employees WHERE id = ?", Long.class, targetEmployeeId);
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
