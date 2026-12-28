package com.teamwell.backend.examsubmission;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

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
 * 검진 결과 목록(API-HEALTH-001) 테스트. local 시드 계정과 가짜 데이터를 쓰므로 MySQL이 필요하다.
 * 클래스 전체 @Transactional로 테스트가 넣은 데이터를 되돌린다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class ExamSubmissionListTest {

    private static final String LIST_PATH = "/api/v1/exam-submissions";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    private ExamSubmissionTestSupport support;
    private String healthToken;
    private long employeeId;
    private long employeeAccountId;
    private long assignmentId;
    private int year;

    @BeforeEach
    void setUp() {
        support = new ExamSubmissionTestSupport(mvc, jdbc, objectMapper);
        healthToken = support.login(ExamSubmissionTestSupport.HEALTH_EMAIL);
        employeeId = support.employeeIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        employeeAccountId = support.accountIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        assignmentId = support.regularAssignmentId(employeeId);
        year = support.examYear(assignmentId);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-001 같은 검진을 다시 낸 경우 목록에는 최신 결과지 한 장만 한 줄로 나온다")
    void resubmittedExamShowsOnlyLatestSubmission() {
        long older = support.insertSubmission(assignmentId, employeeAccountId, "2026-12-10 01:00:00",
                "SUCCEEDED", "2026-11-20", "old.pdf");
        long newer = support.insertSubmission(assignmentId, employeeAccountId, "2026-12-17 05:00:00",
                "SUCCEEDED", "2026-11-21", "new.pdf");
        support.insertJudgment(newer, "GENERAL_DISEASE_SUSPECTED");
        support.insertJudgment(newer, "UNDER_TREATMENT");

        MvcTestResult result = list("?examYear=" + year);

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = body(result).path("data");
        assertThat(data.path("totalCount").asInt()).isEqualTo(1);
        JsonNode item = data.path("items").get(0);
        assertThat(item.path("submissionId").asLong()).isEqualTo(newer).isNotEqualTo(older);
        assertThat(item.path("employeeName").asString()).isEqualTo("테스트직원일");
        assertThat(item.path("judgments")).extracting(JsonNode::asString)
                .containsExactly("GENERAL_DISEASE_SUSPECTED", "UNDER_TREATMENT");
        assertThat(item.path("submittedAt").asString()).isEqualTo("2026-12-17T05:00:00Z");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-002 다른 회사 직원과 퇴사한 직원의 결과지는 목록에 나오지 않는다")
    void otherCompanyAndEndedEmployeesAreHidden() {
        support.insertSubmission(assignmentId, employeeAccountId, "2026-12-17 05:00:00", "SUCCEEDED",
                "2026-11-20", "mine.pdf");
        long otherAssignment = support.insertOtherCompanyAssignment(year);
        support.insertSubmission(otherAssignment, employeeAccountId, "2026-12-17 06:00:00", "SUCCEEDED",
                "2026-11-20", "other.pdf");
        long endedEmployeeId = support.employeeIdByEmail("employee2@teamwell.test");
        long endedAccountId = support.accountIdByEmail("employee2@teamwell.test");
        support.insertSubmission(support.regularAssignmentId(endedEmployeeId), endedAccountId,
                "2026-12-17 07:00:00", "SUCCEEDED", "2026-11-20", "ended.pdf");
        jdbc.update("UPDATE employees SET ended_at = NOW() WHERE id = ?", endedEmployeeId);

        JsonNode data = body(list("?examYear=" + year)).path("data");

        assertThat(data.path("totalCount").asInt()).isEqualTo(1);
        assertThat(data.path("items").get(0).path("employeeNo").asString()).isEqualTo("TEST-0003");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-003 결과지가 하나도 없으면 오류가 아니라 200과 빈 목록이다")
    void noSubmissionsReturnsEmptyList() {
        MvcTestResult result = list("?examYear=" + year);

        assertThat(result).hasStatus(HttpStatus.OK).bodyJson().isLenientlyEqualTo("""
                {"data": {"items": [], "page": 0, "size": 10, "totalCount": 0, "totalPages": 0}}
                """);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-004 결과지 상태는 추출 단계와 최신 검수 이력으로 계산하고 검진일·판정이 없으면 추출 확인 필요가 켜진다")
    void statusAndNeedsCheckAreComputed() {
        long extracting = submissionOf("employee1@teamwell.test", "2026-12-17 01:00:00", "PROCESSING",
                "2026-11-20");
        long approved = submissionOf("employee2@teamwell.test", "2026-12-17 02:00:00", "SUCCEEDED",
                "2026-11-20");
        support.insertJudgment(approved, "NORMAL_A");
        support.insertReview(approved, support.accountIdByEmail(ExamSubmissionTestSupport.HEALTH_EMAIL),
                "APPROVED", null);
        long missingDate = submissionOf(ExamSubmissionTestSupport.HEALTH_EMAIL, "2026-12-17 03:00:00",
                "SUCCEEDED", null);
        support.insertJudgment(missingDate, "NORMAL_B");

        JsonNode items = body(list("?examYear=" + year + "&sort=submittedAt,asc")).path("data").path("items");

        assertThat(items.size()).isEqualTo(3);
        assertThat(items.get(0).path("submissionId").asLong()).isEqualTo(extracting);
        assertThat(items.get(0).path("reviewStatus").asString()).isEqualTo("EXTRACTING");
        assertThat(items.get(0).path("needsCheck").asBoolean()).isFalse();   // 추출 중이면 빈 값이 당연하다
        assertThat(items.get(1).path("reviewStatus").asString()).isEqualTo("APPROVED");
        assertThat(items.get(1).path("needsCheck").asBoolean()).isFalse();
        assertThat(items.get(2).path("reviewStatus").asString()).isEqualTo("PENDING_REVIEW");
        assertThat(items.get(2).path("needsCheck").asBoolean()).isTrue();   // 검진일을 못 읽었다
    }

    @Test
    @DisplayName("UT-BE-HEALTH-209 승인한 결과지는 추출 확인 필요에서 빠진다")
    void approvedSubmissionNoLongerNeedsCheck() {
        long submission = submissionOf("employee1@teamwell.test", "2026-12-17 01:00:00", "SUCCEEDED",
                "2026-11-20");
        support.insertJudgment(submission, "NORMAL_B");
        jdbc.update("UPDATE exam_submissions SET extraction_error_code = 'NAME_MISMATCH' WHERE id = ?",
                submission);
        assertThat(needsCheckInListDetailAndDashboard(submission)).containsExactly(true, true, true);

        support.insertReview(submission, support.accountIdByEmail(ExamSubmissionTestSupport.HEALTH_EMAIL),
                "APPROVED", null);

        assertThat(needsCheckInListDetailAndDashboard(submission)).containsExactly(false, false, false);
    }

    private List<Boolean> needsCheckInListDetailAndDashboard(long submissionId) {
        JsonNode item = body(list("?examYear=" + year)).path("data").path("items").get(0);
        JsonNode detail = body(get(LIST_PATH + "/" + submissionId)).path("data");
        JsonNode dashboard = body(get("/api/v1/dashboards/health?examYear=" + year)).path("data");
        return List.of(item.path("needsCheck").asBoolean(), detail.path("needsCheck").asBoolean(),
                dashboard.path("needsCheckCount").asLong() == 1);
    }

    private MvcTestResult get(String uri) {
        return mvc.get().uri(uri).header("Authorization", "Bearer " + healthToken).exchange();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-005 반려한 뒤 다시 낸 결과지는 검수 대기이고, 반려만 있으면 반려다")
    void rejectedThenResubmittedIsPendingAgain() {
        long reviewer = support.accountIdByEmail(ExamSubmissionTestSupport.HEALTH_EMAIL);
        long rejectedOnly = submissionOf("employee1@teamwell.test", "2026-12-17 01:00:00", "SUCCEEDED",
                "2026-11-20");
        support.insertJudgment(rejectedOnly, "NORMAL_A");
        support.insertReview(rejectedOnly, reviewer, "REJECTED", "판독 불가");
        long first = submissionOf("employee2@teamwell.test", "2026-12-10 01:00:00", "SUCCEEDED", "2026-11-20");
        support.insertReview(first, reviewer, "REJECTED", "판독 불가");
        long resubmitted = submissionOf("employee2@teamwell.test", "2026-12-17 02:00:00", "SUCCEEDED",
                "2026-11-20");
        support.insertJudgment(resubmitted, "NORMAL_A");

        JsonNode rejected = body(list("?examYear=" + year + "&reviewStatus=REJECTED")).path("data");
        JsonNode pending = body(list("?examYear=" + year + "&reviewStatus=PENDING_REVIEW")).path("data");

        assertThat(rejected.path("totalCount").asInt()).isEqualTo(1);
        assertThat(rejected.path("items").get(0).path("submissionId").asLong()).isEqualTo(rejectedOnly);
        assertThat(pending.path("totalCount").asInt()).isEqualTo(1);
        assertThat(pending.path("items").get(0).path("submissionId").asLong()).isEqualTo(resubmitted);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-006 이름·사번으로 찾고 쪽 나누기를 하며 정렬을 바꿀 수 있다")
    void keywordPagingAndSortWork() {
        submissionOf("employee1@teamwell.test", "2026-12-17 01:00:00", "SUCCEEDED", "2026-11-20");
        submissionOf("employee2@teamwell.test", "2026-12-17 02:00:00", "SUCCEEDED", "2026-11-20");

        JsonNode byName = body(list("?examYear=" + year + "&keyword=직원이")).path("data");
        JsonNode byNo = body(list("?examYear=" + year + "&keyword=test-0003")).path("data");
        JsonNode secondPage = body(list("?examYear=" + year + "&size=1&page=1&sort=employeeName,asc")).path("data");

        assertThat(byName.path("totalCount").asInt()).isEqualTo(1);
        assertThat(byName.path("items").get(0).path("employeeNo").asString()).isEqualTo("TEST-0004");
        assertThat(byNo.path("items").get(0).path("employeeNo").asString()).isEqualTo("TEST-0003");
        assertThat(secondPage.path("totalCount").asInt()).isEqualTo(2);
        assertThat(secondPage.path("totalPages").asInt()).isEqualTo(2);
        assertThat(secondPage.path("items").size()).isEqualTo(1);
        // 가나다순이라 "테스트직원이"가 먼저, 두 번째 쪽에는 "테스트직원일"이 온다.
        assertThat(secondPage.path("items").get(0).path("employeeName").asString()).isEqualTo("테스트직원일");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-007 목록을 보는 것만으로는 건강정보 열람 기록을 남기지 않는다")
    void listingDoesNotWriteAccessLog() {
        submissionOf("employee1@teamwell.test", "2026-12-17 01:00:00", "SUCCEEDED", "2026-11-20");
        int before = support.totalAccessLogCount();

        assertThat(list("?examYear=" + year)).hasStatus(HttpStatus.OK);

        assertThat(support.totalAccessLogCount()).isEqualTo(before);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-008 size가 100을 넘거나 허용하지 않는 값이면 400 VALIDATION_FAILED다")
    void invalidQueryIsRejected() {
        List<String> notRejected = new ArrayList<>();
        for (String query : new String[] {"?size=101", "?size=0", "?page=-1", "?reviewStatus=UNKNOWN",
                "?sort=password,desc", "?examType=OTHER"}) {
            MvcTestResult result = list(query);
            if (result.getResponse().getStatus() != HttpStatus.BAD_REQUEST.value()) {
                notRejected.add(query + " -> " + result.getResponse().getStatus());
            }
        }
        assertThat(notRejected).isEmpty();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-009 보건 담당자가 아니면 403이고 로그인하지 않으면 401이다")
    void onlyHealthManagerCanList() {
        assertThat(mvc.get().uri(LIST_PATH)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + support.login(ExamSubmissionTestSupport.HR_EMAIL))
                .exchange()).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri(LIST_PATH)
                .header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + support.login(ExamSubmissionTestSupport.EMPLOYEE_EMAIL))
                .exchange()).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri(LIST_PATH).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    // 직원(이메일)의 올해 정기검진 건에 결과지를 넣는다.
    private long submissionOf(String email, String submittedAt, String extractionStatus, String examinedOn) {
        long employee = support.employeeIdByEmail(email);
        return support.insertSubmission(support.regularAssignmentId(employee), support.accountIdByEmail(email),
                submittedAt, extractionStatus, examinedOn, "file.pdf");
    }

    private MvcTestResult list(String query) {
        return mvc.get().uri(LIST_PATH + query).header(HttpHeaders.AUTHORIZATION, "Bearer " + healthToken)
                .exchange();
    }

    private JsonNode body(MvcTestResult result) {
        return objectMapper.readTree(result.getResponse().getContentAsByteArray());
    }
}
