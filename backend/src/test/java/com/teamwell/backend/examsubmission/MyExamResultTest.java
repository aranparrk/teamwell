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
 * 내 검진 결과 목록(API-EMP-008)과 상세(API-EMP-009) 테스트. MySQL이 필요하다.
 * 테스트마다 트랜잭션을 되돌리므로 넣은 가짜 데이터는 남지 않는다(COM-08).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class MyExamResultTest {

    private static final String URI = "/api/v1/employees/me/exam-results";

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
    @DisplayName("UT-BE-EMP-048 승인된 본인 결과를 최근 검진일 순으로 판정과 함께 준다")
    void listsApprovedResults() {
        long older = insertResult(1903, 1, "1903-05-01", "APPROVED");
        support.insertJudgment(older, "NORMAL_B");
        support.insertJudgment(older, "UNDER_TREATMENT");
        long newer = insertResult(1903, 2, "1903-06-01", "APPROVED");
        insertResult(1904, 1, "1904-05-01", "APPROVED");

        JsonNode data = data(get(URI + "?examYear=1903", token));

        assertThat(data.path("totalCount").asLong()).isEqualTo(2);
        assertThat(data.path("items").get(0).path("submissionId").asLong()).isEqualTo(newer);
        assertThat(data.path("items").get(0).path("judgments").size()).isZero();
        JsonNode second = data.path("items").get(1);
        assertThat(second.path("submissionId").asLong()).isEqualTo(older);
        assertThat(second.path("examYear").asInt()).isEqualTo(1903);
        assertThat(second.path("examType").asString()).isEqualTo("ADDITIONAL");
        assertThat(second.path("examinedOn").asString()).isEqualTo("1903-05-01");
        assertThat(second.path("judgments").get(0).asString()).isEqualTo("NORMAL_B");
        assertThat(second.path("judgments").get(1).asString()).isEqualTo("UNDER_TREATMENT");
    }

    @Test
    @DisplayName("UT-BE-EMP-049 마지막 검수가 승인인 결과만 보이고 승인이 취소되면 목록과 상세에서 빠진다")
    void hidesNotApproved() {
        long waiting = insertResult(1903, 1, "1903-01-01");
        long rejected = insertResult(1903, 2, "1903-01-02", "REJECTED");
        long revoked = insertResult(1903, 3, "1903-01-03", "APPROVED", "APPROVAL_REVOKED");
        long approvedAgain = insertResult(1903, 4, "1903-01-04", "APPROVED", "APPROVAL_REVOKED", "APPROVED");

        JsonNode data = data(get(URI + "?examYear=1903", token));

        assertThat(data.path("totalCount").asLong()).isEqualTo(1);
        assertThat(data.path("items").get(0).path("submissionId").asLong()).isEqualTo(approvedAgain);
        for (long id : new long[] {waiting, rejected, revoked}) {
            assertError(get(URI + "/" + id, token), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
            assertThat(support.accessLogCount(id, "VIEW_RESULT")).isZero();
        }
    }

    @Test
    @DisplayName("UT-BE-EMP-050 소견 검색·정렬·쪽 나누기를 지키고 허용하지 않은 값은 400이다")
    void searchesAndChecksRange() {
        long first = insertResult(1903, 1, "1903-05-01", "APPROVED");
        insertResult(1903, 2, "1903-06-01", "APPROVED");
        String year = URI + "?examYear=1903";

        assertThat(data(get(URI + "?examYear=1904", token)).path("items").size()).isZero();
        assertThat(data(get(year + "&keyword=예시", token)).path("totalCount").asLong()).isEqualTo(2);
        assertThat(data(get(year + "&keyword=없는말", token)).path("totalCount").asLong()).isZero();
        assertThat(data(get(year + "&sort=examYear,asc", token)).path("totalCount").asLong()).isEqualTo(2);

        JsonNode page = data(get(year + "&sort=examinedOn,asc&size=1", token));
        assertThat(page.path("items").get(0).path("submissionId").asLong()).isEqualTo(first);
        assertThat(page.path("totalPages").asInt()).isEqualTo(2);

        assertError(get(URI + "?size=101", token), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertError(get(URI + "?sort=overallFinding", token), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertError(get(URI + "?examYear=99", token), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
    }

    @Test
    @DisplayName("UT-BE-EMP-051 상세는 판정·수치·소견을 주고 열 때마다 열람 기록을 한 줄 남기며 목록은 남기지 않는다")
    void recordsEveryDetailView() {
        long id = insertResult(1903, 1, "1903-05-01", "APPROVED");
        support.insertJudgment(id, "NORMAL_B");
        support.insertResultItem(id);

        data(get(URI, token));
        assertThat(support.accessLogCount(id, "VIEW_RESULT")).isZero();
        JsonNode data = data(get(URI + "/" + id, token));

        assertThat(data.path("overallFinding").asString()).isEqualTo("예시 소견");
        assertThat(data.path("judgments").get(0).asString()).isEqualTo("NORMAL_B");
        JsonNode item = data.path("items").get(0);
        assertThat(item.path("itemCode").asString()).isEqualTo("FBS");
        assertThat(item.path("numericValue").asDouble()).isEqualTo(110);
        assertThat(item.path("textValue").isNull()).isTrue();
        assertThat(item.path("unit").asString()).isEqualTo("mg/dL");
        assertThat(item.path("referenceRange").asString()).isEqualTo("70~99");
        assertLog(id, support.companyId(), employeeId);

        data(get(URI + "/" + id, token));
        assertThat(support.accessLogCount(id, "VIEW_RESULT")).isEqualTo(2);
    }

    @Test
    @DisplayName("UT-BE-EMP-052 다른 사람의 결과와 없는 결과는 404이고 열람 기록도 남기지 않는다")
    void hidesOthers() {
        long id = insertResult(1903, 1, "1903-05-01", "APPROVED");
        String other = support.login("employee2@teamwell.test");
        String healthManager = support.login(ExamSubmissionTestSupport.HEALTH_EMAIL);

        assertThat(data(get(URI + "?examYear=1903", other)).path("totalCount").asLong()).isZero();
        assertError(get(URI + "/" + id, other), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
        assertError(get(URI + "/" + id, healthManager), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
        assertError(get(URI + "/999999999", token), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
        assertThat(support.accessLogCount(id, "VIEW_RESULT")).isZero();
    }

    @Test
    @DisplayName("UT-BE-EMP-053 이전 직장의 본인 결과는 상세만 열리고 검진 당시 회사로 기록한다")
    void opensPreviousCompanyResult() {
        long assignment = support.insertOtherCompanyAssignment(1903);
        Map<String, Object> previous = jdbc.queryForMap("SELECT e.id, e.company_id FROM employees e "
                + "JOIN exam_assignments a ON a.employee_id = e.id WHERE a.id = ?", assignment);
        long previousEmployeeId = ((Number) previous.get("id")).longValue();
        long previousCompanyId = ((Number) previous.get("company_id")).longValue();
        jdbc.update("UPDATE employees SET ended_at = '1903-12-31 00:00:00' WHERE id = ?", previousEmployeeId);
        long id = support.insertSubmission(assignment, accountId, "2026-01-02 01:00:00", "SUCCEEDED", "1903-05-01",
                "fake.pdf");
        support.insertReview(id, reviewerId, "APPROVED", null);
        // 소속 이력에 내 계정이 연결되기 전에는 다른 사람의 결과다.
        assertError(get(URI + "/" + id, token), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
        jdbc.update("INSERT INTO employee_affiliation_history (employee_id, account_id, ended_at) "
                + "VALUES (?, ?, '1903-12-31 00:00:00')", previousEmployeeId, accountId);

        assertThat(data(get(URI + "/" + id, token)).path("submissionId").asLong()).isEqualTo(id);
        assertLog(id, previousCompanyId, previousEmployeeId);
        assertThat(data(get(URI + "?examYear=1903", token)).path("totalCount").asLong()).isZero();
    }

    @Test
    @DisplayName("UT-BE-EMP-054 로그인하지 않으면 401, 소속이 없거나 끝난 계정은 403이다")
    void rejectsWithoutAffiliation() {
        long id = insertResult(1903, 1, "1903-05-01", "APPROVED");
        String operator = support.login("operator@teamwell.test");

        assertError(get(URI, null), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertError(get(URI, operator), HttpStatus.FORBIDDEN, "FORBIDDEN");

        // 앞 요청이 읽어 둔 직원 정보가 남아 있으면 바뀐 소속이 보이지 않으므로 비우고 다시 읽게 한다.
        jdbc.update("UPDATE employees SET ended_at = UTC_TIMESTAMP() WHERE id = ?", employeeId);
        entityManager.clear();
        assertError(get(URI, token), HttpStatus.FORBIDDEN, "FORBIDDEN");
        assertError(get(URI + "/" + id, token), HttpStatus.FORBIDDEN, "FORBIDDEN");
    }

    /** 본인의 추가검진 건에 결과지를 한 장 내고, 검수 처리를 순서대로 쌓는다. */
    private long insertResult(int examYear, int roundNo, String examinedOn, String... actions) {
        jdbc.update("INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no) "
                + "VALUES (?, ?, 'ADDITIONAL', ?)", employeeId, examYear, roundNo);
        long assignmentId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        long id = support.insertSubmission(assignmentId, accountId, "2026-01-02 01:00:00", "SUCCEEDED", examinedOn,
                "fake.pdf");
        for (String action : actions) {
            support.insertReview(id, reviewerId, action, "APPROVED".equals(action) ? null : "예시 사유");
        }
        return id;
    }

    private void assertLog(long submissionId, long companyId, long subjectEmployeeId) {
        Map<String, Object> log = jdbc.queryForMap("SELECT company_id, actor_account_id, subject_employee_id "
                + "FROM health_data_access_logs WHERE exam_submission_id = ? AND access_type = 'VIEW_RESULT'",
                submissionId);
        assertThat(log).containsEntry("company_id", companyId)
                .containsEntry("actor_account_id", accountId)
                .containsEntry("subject_employee_id", subjectEmployeeId);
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
