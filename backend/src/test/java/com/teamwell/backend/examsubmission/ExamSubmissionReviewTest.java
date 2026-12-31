package com.teamwell.backend.examsubmission;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import com.teamwell.backend.notification.NotificationSentEvent;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * 결과지 승인·반려·승인 취소(API-HEALTH-004) 테스트. MySQL이 필요하다.
 * 테스트마다 트랜잭션을 되돌리므로 넣은 가짜 데이터는 남지 않는다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
@RecordApplicationEvents
class ExamSubmissionReviewTest {

    @Autowired
    private ApplicationEvents applicationEvents;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    private ExamSubmissionTestSupport support;
    private String healthToken;
    private long healthAccountId;
    private long employeeAccountId;
    private long assignmentId;
    private long submission;
    // 개발 DB에 이미 있는 기록과 섞이지 않도록, 테스트 시작 때의 건수를 기준으로 늘어난 만큼만 센다.
    private int baseReviews;
    private int baseNotifications;

    @BeforeEach
    void setUp() {
        support = new ExamSubmissionTestSupport(mvc, jdbc, objectMapper);
        baseReviews = jdbc.queryForObject("SELECT COUNT(*) FROM exam_submission_reviews", Integer.class);
        baseNotifications = jdbc.queryForObject("SELECT COUNT(*) FROM notifications", Integer.class);
        healthToken = support.login(ExamSubmissionTestSupport.HEALTH_EMAIL);
        healthAccountId = support.accountIdByEmail(ExamSubmissionTestSupport.HEALTH_EMAIL);
        employeeAccountId = support.accountIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        assignmentId = support.regularAssignmentId(support.employeeIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL));
        // 글자를 다 읽은 결과지(검진일·판정 있음). 아직 검수 이력이 없어 검수 대기다.
        submission = support.insertSubmission(assignmentId, employeeAccountId, "2026-12-17 05:00:00",
                "SUCCEEDED", "2026-11-20", "sample.pdf");
        support.insertJudgment(submission, "GENERAL_DISEASE_SUSPECTED");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-026 검수 대기 결과지를 승인하면 201 APPROVED이고 알림은 없으며 수검 상태도 그대로다")
    void approveWritesReviewWithoutNotification() {
        String attendanceBefore = attendanceStatus();

        MvcTestResult result = review(submission, """
                {"action": "APPROVED"}
                """);

        assertThat(result).hasStatus(HttpStatus.CREATED).bodyJson().isLenientlyEqualTo("""
                {"data": {"submissionId": %d, "action": "APPROVED", "reviewStatus": "APPROVED",
                          "notificationId": null, "deliveryStatus": null}}
                """.formatted(submission));
        assertThat(result).bodyJson().extractingPath("$.data.reviewedAt").asString().endsWith("Z");
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT reviewer_account_id, reason, exam_info_manually_entered FROM exam_submission_reviews "
                        + "WHERE exam_submission_id = ?", submission);
        assertThat(((Number) row.get("reviewer_account_id")).longValue()).isEqualTo(healthAccountId);
        assertThat(row.get("reason")).isNull();
        assertThat(row.get("exam_info_manually_entered")).isEqualTo(false);
        assertThat(notificationCount()).isZero();
        assertThat(attendanceStatus()).isEqualTo(attendanceBefore);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-027 반려하면 사유와 처리한 사람이 남고 EXAM_REJECTED 알림 1건과 SENT 발송 기록이 생긴다")
    void rejectWritesReviewAndNotification() {
        MvcTestResult result = review(submission, """
                {"action": "REJECTED", "reason": "  글자를 읽을 수 없습니다(흐림·잘림).  "}
                """);

        assertThat(result).hasStatus(HttpStatus.CREATED).bodyJson().isLenientlyEqualTo("""
                {"data": {"action": "REJECTED", "reviewStatus": "REJECTED", "deliveryStatus": "SENT"}}
                """);
        long notificationId = objectMapper.readTree(result.getResponse().getContentAsByteArray())
                .path("data").path("notificationId").asLong();
        assertThat(jdbc.queryForObject(
                "SELECT reason FROM exam_submission_reviews WHERE exam_submission_id = ?", String.class, submission))
                .isEqualTo("글자를 읽을 수 없습니다(흐림·잘림).");
        Map<String, Object> notification = jdbc.queryForMap(
                "SELECT notification_type, exam_assignment_id, body FROM notifications WHERE id = ?", notificationId);
        assertThat(notification.get("notification_type")).isEqualTo("EXAM_REJECTED");
        assertThat(((Number) notification.get("exam_assignment_id")).longValue()).isEqualTo(assignmentId);
        assertThat(notification.get("body")).isEqualTo("글자를 읽을 수 없습니다(흐림·잘림).");
        assertThat(jdbc.queryForObject(
                "SELECT delivery_status FROM notification_deliveries WHERE notification_id = ?", String.class,
                notificationId)).isEqualTo("SENT");
        assertThat(notificationCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-COMMON-039 반려하면 결과지 주인의 화면에 실시간으로 알릴 신호가 한 번 생긴다")
    void rejectSignalsRealtimeNotification() {
        review(submission, """
                {"action": "REJECTED", "reason": "사유(가짜)"}
                """);

        assertThat(applicationEvents.stream(NotificationSentEvent.class)).singleElement()
                .satisfies(event -> assertThat(event.accountId()).isEqualTo(employeeAccountId));
    }

    @Test
    @DisplayName("UT-BE-HEALTH-028 승인을 취소하면 검수 대기로 돌아가고 승인→취소→재승인 이력이 모두 남는다")
    void revokeReturnsToPendingAndKeepsHistory() {
        review(submission, "{\"action\": \"APPROVED\"}");

        assertThat(review(submission, """
                {"action": "APPROVAL_REVOKED", "reason": "원본과 다시 비교가 필요해요."}
                """)).hasStatus(HttpStatus.CREATED).bodyJson().isLenientlyEqualTo("""
                {"data": {"action": "APPROVAL_REVOKED", "reviewStatus": "PENDING_REVIEW"}}
                """);
        assertThat(review(submission, "{\"action\": \"APPROVED\"}")).hasStatus(HttpStatus.CREATED);

        assertThat(jdbc.queryForList(
                "SELECT action FROM exam_submission_reviews WHERE exam_submission_id = ? ORDER BY id",
                String.class, submission)).containsExactly("APPROVED", "APPROVAL_REVOKED", "APPROVED");
        assertThat(notificationCount()).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-029 반려·승인 취소에 사유가 없거나 공백뿐이거나 501자이면 400이고 아무것도 저장하지 않는다")
    void reasonIsRequiredAndLimited() {
        String tooLong = "가".repeat(501);
        for (String body : List.of(
                "{\"action\": \"REJECTED\"}",
                "{\"action\": \"REJECTED\", \"reason\": \"   \"}",
                "{\"action\": \"REJECTED\", \"reason\": \"" + tooLong + "\"}")) {
            assertThat(review(submission, body)).as(body.substring(0, Math.min(60, body.length())))
                    .hasStatus(HttpStatus.BAD_REQUEST).bodyJson().isLenientlyEqualTo("""
                            {"error": {"code": "VALIDATION_FAILED"}}
                            """);
        }
        assertThat(reviewCount()).isZero();
        assertThat(notificationCount()).isZero();

        // 500자는 허용한다.
        assertThat(review(submission, "{\"action\": \"REJECTED\", \"reason\": \"" + "가".repeat(500) + "\"}"))
                .hasStatus(HttpStatus.CREATED);
        // 승인 취소도 사유가 없으면 400이다(상태 확인보다 입력 확인이 먼저).
        assertThat(review(submission, "{\"action\": \"APPROVAL_REVOKED\"}")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(reviewCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-030 허용하지 않는 처리 종류와 승인 외 처리에 검진일·판정을 보내면 400이다")
    void invalidActionAndManualValuesOutsideApproval() {
        assertThat(review(submission, "{\"action\": \"DELETE\"}")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(review(submission, "{}")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(review(submission, """
                {"action": "REJECTED", "reason": "사유", "examinedOn": "2026-11-20"}
                """)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(review(submission, """
                {"action": "REJECTED", "reason": "사유", "judgments": ["NORMAL_A"]}
                """)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(reviewCount()).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-031 다른 보건 담당자가 있으면 본인 결과지는 승인·반려·승인 취소 모두 403이다")
    void ownSubmissionIsForbidden() {
        support.insertSecondHealthManager();
        long ownAssignment = support.regularAssignmentId(
                support.employeeIdByEmail(ExamSubmissionTestSupport.HEALTH_EMAIL));
        long own = support.insertSubmission(ownAssignment, healthAccountId, "2026-12-17 05:00:00", "SUCCEEDED",
                "2026-11-20", "sample.pdf");
        support.insertJudgment(own, "NORMAL_A");

        for (String body : List.of("{\"action\": \"APPROVED\"}",
                "{\"action\": \"REJECTED\", \"reason\": \"사유\"}",
                "{\"action\": \"APPROVAL_REVOKED\", \"reason\": \"사유\"}")) {
            assertThat(review(own, body)).hasStatus(HttpStatus.FORBIDDEN).bodyJson().isLenientlyEqualTo("""
                    {"error": {"code": "FORBIDDEN"}}
                    """);
        }
        assertThat(reviewCount()).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-032 검진일이 비었는데 입력 없이 승인하면 409이고, 판정이 비어도 같다")
    void approveWithoutRequiredValuesIsConflict() {
        long noDate = support.insertSubmission(support.regularAssignmentId(
                support.employeeIdByEmail("employee2@teamwell.test")),
                support.accountIdByEmail("employee2@teamwell.test"), "2026-12-17 06:00:00", "SUCCEEDED", null,
                "sample.pdf");
        support.insertJudgment(noDate, "NORMAL_A");
        long noJudgment = support.insertSubmission(support.regularAssignmentId(
                support.employeeIdByEmail(ExamSubmissionTestSupport.HR_EMAIL)),
                support.accountIdByEmail(ExamSubmissionTestSupport.HR_EMAIL), "2026-12-17 07:00:00", "SUCCEEDED",
                "2026-11-20", "sample.pdf");

        for (long id : new long[] {noDate, noJudgment}) {
            assertThat(review(id, "{\"action\": \"APPROVED\"}")).as("submission " + id)
                    .hasStatus(HttpStatus.CONFLICT).bodyJson().isLenientlyEqualTo("""
                            {"error": {"code": "INVALID_STATE"}}
                            """);
        }
        // 날짜만 보내고 판정이 비어 있으면 여전히 막힌다.
        assertThat(review(noJudgment, "{\"action\": \"APPROVED\", \"judgments\": []}"))
                .hasStatus(HttpStatus.CONFLICT);
        assertThat(reviewCount()).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-033 못 읽은 판정을 입력하고 승인하면 판정이 저장되고 직접 입력 표시가 켜진다")
    void approveWithManualJudgments() {
        long noJudgment = support.insertSubmission(support.regularAssignmentId(
                support.employeeIdByEmail("employee2@teamwell.test")),
                support.accountIdByEmail("employee2@teamwell.test"), "2026-12-17 06:00:00", "SUCCEEDED",
                "2026-11-20", "sample.pdf");

        assertThat(review(noJudgment, """
                {"action": "APPROVED", "judgments": ["NORMAL_A", "NORMAL_A", "UNDER_TREATMENT"]}
                """)).hasStatus(HttpStatus.CREATED).bodyJson().isLenientlyEqualTo("""
                {"data": {"action": "APPROVED", "reviewStatus": "APPROVED"}}
                """);

        assertThat(jdbc.queryForList(
                "SELECT judgment_code FROM exam_submission_judgments WHERE exam_submission_id = ? ORDER BY id",
                String.class, noJudgment)).containsExactly("NORMAL_A", "UNDER_TREATMENT");
        assertThat(manualFlag(noJudgment)).isTrue();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-034 못 읽은 검진일을 입력하고 승인하면 검진일이 저장되고, 읽은 값은 보낸 값으로 고친다")
    void approveWithEnteredValuesReplacesMachineValues() {
        long noDate = support.insertSubmission(support.regularAssignmentId(
                support.employeeIdByEmail("employee2@teamwell.test")),
                support.accountIdByEmail("employee2@teamwell.test"), "2026-12-17 06:00:00", "SUCCEEDED", null,
                "sample.pdf");
        support.insertJudgment(noDate, "NORMAL_A");

        assertThat(review(noDate, """
                {"action": "APPROVED", "examinedOn": "2026-10-05", "judgments": ["UNDER_TREATMENT"]}
                """)).hasStatus(HttpStatus.CREATED);

        assertThat(jdbc.queryForObject("SELECT examined_on FROM exam_submissions WHERE id = ?", java.sql.Date.class,
                noDate).toString()).isEqualTo("2026-10-05");
        // 이미 읽은 판정도 보낸 값으로 고친다.
        assertThat(jdbc.queryForList(
                "SELECT judgment_code FROM exam_submission_judgments WHERE exam_submission_id = ?",
                String.class, noDate)).containsExactly("UNDER_TREATMENT");
        assertThat(manualFlag(noDate)).isTrue();

        // 다 읽힌 결과지를 입력 없이 승인하면 직접 입력 표시는 꺼져 있다.
        review(submission, "{\"action\": \"APPROVED\"}");
        assertThat(manualFlag(submission)).isFalse();
        assertThat(jdbc.queryForObject("SELECT examined_on FROM exam_submissions WHERE id = ?", java.sql.Date.class,
                submission).toString()).isEqualTo("2026-11-20");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-208 승인할 때 읽은 값을 고치면 바뀌고 직접 입력 표시가 켜진다. 같은 값이면 켜지지 않는다")
    void approveMarksManualOnlyWhenChanged() {
        support.insertJudgment(submission, "NORMAL_B");

        // 순서만 다르고 값이 같으면 바꾼 것이 아니다.
        assertThat(review(submission, """
                {"action": "APPROVED", "examinedOn": "2026-11-20",
                 "judgments": ["NORMAL_B", "GENERAL_DISEASE_SUSPECTED"]}
                """)).hasStatus(HttpStatus.CREATED);
        assertThat(manualFlag(submission)).isFalse();

        review(submission, "{\"action\": \"APPROVAL_REVOKED\", \"reason\": \"다시 확인\"}");
        // 하나는 남기고, 하나는 지우고, 하나는 새로 넣는다. 빈 목록이 아닌 보낸 목록이 그대로 남는다.
        assertThat(review(submission, """
                {"action": "APPROVED", "examinedOn": "2026-11-19",
                 "judgments": ["NORMAL_B", "UNDER_TREATMENT"]}
                """)).hasStatus(HttpStatus.CREATED);

        assertThat(jdbc.queryForList(
                "SELECT judgment_code FROM exam_submission_judgments WHERE exam_submission_id = ?",
                String.class, submission)).containsExactlyInAnyOrder("NORMAL_B", "UNDER_TREATMENT");
        assertThat(jdbc.queryForObject("SELECT examined_on FROM exam_submissions WHERE id = ?", java.sql.Date.class,
                submission).toString()).isEqualTo("2026-11-19");
        assertThat(jdbc.queryForList(
                "SELECT exam_info_manually_entered FROM exam_submission_reviews "
                        + "WHERE exam_submission_id = ? AND action = 'APPROVED' ORDER BY id",
                Boolean.class, submission)).containsExactly(false, true);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-035 이미 처리된 건과 검수 대기가 아닌 건은 다시 승인·반려할 수 없고 승인 상태가 아니면 취소할 수 없다")
    void invalidStateTransitionsAreConflict() {
        assertThat(review(submission, "{\"action\": \"APPROVAL_REVOKED\", \"reason\": \"사유\"}"))
                .as("검수 대기에서 취소").hasStatus(HttpStatus.CONFLICT);
        assertThat(review(submission, "{\"action\": \"APPROVED\"}")).hasStatus(HttpStatus.CREATED);
        assertThat(review(submission, "{\"action\": \"APPROVED\"}")).as("두 번째 승인")
                .hasStatus(HttpStatus.CONFLICT).bodyJson().isLenientlyEqualTo("""
                        {"error": {"code": "INVALID_STATE"}}
                        """);
        assertThat(review(submission, "{\"action\": \"REJECTED\", \"reason\": \"사유\"}")).as("승인 뒤 반려")
                .hasStatus(HttpStatus.CONFLICT);
        assertThat(reviewCount()).isEqualTo(1);
        assertThat(notificationCount()).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-036 글자를 아직 읽는 중인 결과지는 승인·반려할 수 없다")
    void extractingSubmissionIsConflict() {
        long extracting = support.insertSubmission(support.regularAssignmentId(
                support.employeeIdByEmail("employee2@teamwell.test")),
                support.accountIdByEmail("employee2@teamwell.test"), "2026-12-17 06:00:00", "PROCESSING", null,
                "sample.pdf");

        assertThat(review(extracting, "{\"action\": \"APPROVED\", \"examinedOn\": \"2026-10-05\", \"judgments\": [\"NORMAL_A\"]}"))
                .hasStatus(HttpStatus.CONFLICT);
        assertThat(review(extracting, "{\"action\": \"REJECTED\", \"reason\": \"사유\"}"))
                .hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-037 재제출로 최신이 아니게 된 결과지는 어떤 처리도 409이고 새 결과지는 처리할 수 있다")
    void olderSubmissionIsConflict() {
        long newer = support.insertSubmission(assignmentId, employeeAccountId, "2026-12-18 05:00:00", "SUCCEEDED",
                "2026-11-20", "sample.pdf");
        support.insertJudgment(newer, "NORMAL_A");

        assertThat(review(submission, "{\"action\": \"APPROVED\"}")).hasStatus(HttpStatus.CONFLICT);
        assertThat(review(submission, "{\"action\": \"REJECTED\", \"reason\": \"사유\"}"))
                .hasStatus(HttpStatus.CONFLICT);
        assertThat(review(newer, "{\"action\": \"APPROVED\"}")).hasStatus(HttpStatus.CREATED);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-038 사후관리 대상으로 지정된 뒤에는 승인을 취소할 수 없다")
    void revokeAfterFollowUpIsConflict() {
        review(submission, "{\"action\": \"APPROVED\"}");
        jdbc.update("INSERT INTO follow_up_cases (exam_assignment_id, exam_submission_id, employee_id, "
                + "designated_by_account_id) VALUES (?, ?, ?, ?)", assignmentId, submission,
                support.employeeIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL), healthAccountId);

        assertThat(review(submission, "{\"action\": \"APPROVAL_REVOKED\", \"reason\": \"사유\"}"))
                .hasStatus(HttpStatus.CONFLICT).bodyJson().isLenientlyEqualTo("""
                        {"error": {"code": "INVALID_STATE"}}
                        """);
        assertThat(reviewCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-039 다른 회사·퇴사한 직원·없는 결과지는 404이다")
    void hiddenSubmissionsAreNotFound() {
        int year = support.examYear(assignmentId);
        long other = support.insertSubmission(support.insertOtherCompanyAssignment(year), employeeAccountId,
                "2026-12-17 05:00:00", "SUCCEEDED", "2026-11-20", "sample.pdf");
        long endedEmployeeId = support.employeeIdByEmail("employee2@teamwell.test");
        long ended = support.insertSubmission(support.regularAssignmentId(endedEmployeeId),
                support.accountIdByEmail("employee2@teamwell.test"), "2026-12-17 06:00:00", "SUCCEEDED",
                "2026-11-20", "sample.pdf");
        jdbc.update("UPDATE employees SET ended_at = NOW() WHERE id = ?", endedEmployeeId);

        for (long id : new long[] {other, ended, 999_999_999L}) {
            assertThat(review(id, "{\"action\": \"APPROVED\"}")).as("submission " + id)
                    .hasStatus(HttpStatus.NOT_FOUND).bodyJson().isLenientlyEqualTo("""
                            {"error": {"code": "RESOURCE_NOT_FOUND"}}
                            """);
        }
        assertThat(reviewCount()).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-040 인사 담당자·임직원은 403이고 로그인하지 않으면 401이다")
    void otherRolesAreForbidden() {
        for (String email : new String[] {ExamSubmissionTestSupport.HR_EMAIL,
                ExamSubmissionTestSupport.EMPLOYEE_EMAIL}) {
            assertThat(mvc.post().uri("/api/v1/exam-submissions/" + submission + "/reviews")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + support.login(email))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"action\": \"APPROVED\"}").exchange())
                    .as(email).hasStatus(HttpStatus.FORBIDDEN);
        }
        assertThat(mvc.post().uri("/api/v1/exam-submissions/" + submission + "/reviews")
                .contentType(MediaType.APPLICATION_JSON).content("{\"action\": \"APPROVED\"}").exchange())
                .hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(reviewCount()).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-041 승인하면 상세의 상태가 검수 완료로, 반려하면 반려로 바뀌어 보이고 반려 알림 정보가 함께 온다")
    void detailReflectsReview() {
        review(submission, "{\"action\": \"APPROVED\"}");
        assertThat(detail(submission)).bodyJson().isLenientlyEqualTo("""
                {"data": {"reviewStatus": "APPROVED",
                          "reviews": [{"action": "APPROVED", "reviewerName": "테스트보건",
                                       "examInfoManuallyEntered": false}]}}
                """);

        review(submission, "{\"action\": \"APPROVAL_REVOKED\", \"reason\": \"재확인\"}");
        assertThat(detail(submission)).bodyJson().isLenientlyEqualTo("""
                {"data": {"reviewStatus": "PENDING_REVIEW"}}
                """);
        review(submission, "{\"action\": \"REJECTED\", \"reason\": \"쪽 누락\"}");
        assertThat(detail(submission)).bodyJson().isLenientlyEqualTo("""
                {"data": {"reviewStatus": "REJECTED", "rejectionNotice": {"deliveryStatus": "SENT"}}}
                """);
    }

    private MvcTestResult review(long submissionId, String json) {
        return mvc.post().uri("/api/v1/exam-submissions/" + submissionId + "/reviews")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + healthToken)
                .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private MvcTestResult detail(long submissionId) {
        return mvc.get().uri("/api/v1/exam-submissions/" + submissionId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + healthToken).exchange();
    }

    private int reviewCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM exam_submission_reviews", Integer.class) - baseReviews;
    }

    private int notificationCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM notifications", Integer.class) - baseNotifications;
    }

    private String attendanceStatus() {
        return jdbc.queryForObject("SELECT attendance_status FROM exam_assignments WHERE id = ?", String.class,
                assignmentId);
    }

    private boolean manualFlag(long submissionId) {
        return jdbc.queryForObject(
                "SELECT exam_info_manually_entered FROM exam_submission_reviews WHERE exam_submission_id = ? "
                        + "ORDER BY id DESC LIMIT 1", Boolean.class, submissionId);
    }
}
