package com.teamwell.backend.examsubmission;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * 검진 결과 상세(API-HEALTH-002)와 원본 PDF(API-HEALTH-003) 테스트.
 * PDF 파일은 테스트마다 임시 폴더에 가짜 내용으로 만든다. MySQL이 필요하다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class ExamSubmissionDetailTest {

    private static final Path PDF_DIR = createPdfDir();

    @DynamicPropertySource
    static void pdfStorage(DynamicPropertyRegistry registry) {
        registry.add("teamwell.pdf.storage-dir", PDF_DIR::toString);
    }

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
    private int year;

    @BeforeEach
    void setUp() throws IOException {
        support = new ExamSubmissionTestSupport(mvc, jdbc, objectMapper);
        healthToken = support.login(ExamSubmissionTestSupport.HEALTH_EMAIL);
        healthAccountId = support.accountIdByEmail(ExamSubmissionTestSupport.HEALTH_EMAIL);
        employeeAccountId = support.accountIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        assignmentId = support.regularAssignmentId(support.employeeIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL));
        year = support.examYear(assignmentId);
        Files.writeString(PDF_DIR.resolve("sample.pdf"), "%PDF-1.4 가짜 내용", StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-010 상세를 열면 판정·검사 항목·종합 소견·검수 이력을 주고 VIEW_RESULT 기록을 한 줄 남긴다")
    void detailReturnsContentAndWritesAccessLog() {
        long submission = support.insertSubmission(assignmentId, employeeAccountId, "2026-12-17 05:00:00",
                "SUCCEEDED", "2026-11-20", "sample.pdf");
        support.insertJudgment(submission, "GENERAL_DISEASE_SUSPECTED");
        support.insertResultItem(submission);
        support.insertReview(submission, healthAccountId, "APPROVED", null);
        support.insertReview(submission, healthAccountId, "APPROVAL_REVOKED", "재확인");

        MvcTestResult result = get("/api/v1/exam-submissions/" + submission);

        assertThat(result).hasStatus(HttpStatus.OK).bodyJson().isLenientlyEqualTo("""
                {"data": {
                  "submissionId": %d,
                  "employee": {"employeeNo": "TEST-0003", "name": "테스트직원일", "department": "개발팀"},
                  "examYear": %d, "examType": "REGULAR", "roundNo": 1,
                  "examinedOn": "2026-11-20", "submittedAt": "2026-12-17T05:00:00Z", "latest": true,
                  "extractionStatus": "SUCCEEDED", "needsCheck": false,
                  "judgments": ["GENERAL_DISEASE_SUSPECTED"],
                  "items": [{"itemCode": "FBS", "itemName": "공복혈당", "numericValue": 110,
                             "unit": "mg/dL", "referenceRange": "70~99"}],
                  "overallFinding": "예시 소견",
                  "reviewStatus": "PENDING_REVIEW",
                  "reviews": [{"action": "APPROVED", "reviewerName": "테스트보건"},
                              {"action": "APPROVAL_REVOKED", "reason": "재확인"}],
                  "rejectionNotice": null, "followUpCaseId": null, "ownRecord": false
                }}
                """.formatted(submission, year));
        assertThat(support.accessLogCount(submission, "VIEW_RESULT")).isEqualTo(1);
        // 열 때마다 기록한다.
        get("/api/v1/exam-submissions/" + submission);
        assertThat(support.accessLogCount(submission, "VIEW_RESULT")).isEqualTo(2);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-011 재제출한 검진 건의 이전 결과지는 latest가 false다")
    void olderSubmissionIsNotLatest() {
        long older = support.insertSubmission(assignmentId, employeeAccountId, "2026-12-10 01:00:00",
                "SUCCEEDED", "2026-11-20", "sample.pdf");
        support.insertSubmission(assignmentId, employeeAccountId, "2026-12-17 05:00:00", "SUCCEEDED",
                "2026-11-20", "sample.pdf");

        assertThat(get("/api/v1/exam-submissions/" + older)).hasStatus(HttpStatus.OK).bodyJson()
                .isLenientlyEqualTo("""
                        {"data": {"submissionId": %d, "latest": false}}
                        """.formatted(older));
    }

    @Test
    @DisplayName("UT-BE-HEALTH-012 보건 담당자 본인의 결과지는 ownRecord가 true다")
    void ownRecordIsMarked() {
        long ownAssignment = support.regularAssignmentId(
                support.employeeIdByEmail(ExamSubmissionTestSupport.HEALTH_EMAIL));
        long submission = support.insertSubmission(ownAssignment, healthAccountId, "2026-12-17 05:00:00",
                "SUCCEEDED", "2026-11-20", "sample.pdf");

        assertThat(get("/api/v1/exam-submissions/" + submission)).hasStatus(HttpStatus.OK).bodyJson()
                .isLenientlyEqualTo("""
                        {"data": {"ownRecord": true}}
                        """);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-013 반려한 결과지는 반려 알림과 발송 결과를 함께 준다")
    void rejectedSubmissionShowsRejectionNotice() {
        long submission = support.insertSubmission(assignmentId, employeeAccountId, "2026-12-17 05:00:00",
                "SUCCEEDED", "2026-11-20", "sample.pdf");
        support.insertReview(submission, healthAccountId, "REJECTED", "판독 불가");
        jdbc.update("INSERT INTO notifications (exam_assignment_id, created_by_account_id, notification_type, "
                + "title, body) VALUES (?, ?, 'EXAM_REJECTED', '반려(가짜)', '사유(가짜)')",
                assignmentId, healthAccountId);
        long notificationId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status) VALUES (?, 'FAILED')",
                notificationId);

        assertThat(get("/api/v1/exam-submissions/" + submission)).hasStatus(HttpStatus.OK).bodyJson()
                .isLenientlyEqualTo("""
                        {"data": {"reviewStatus": "REJECTED",
                                  "rejectionNotice": {"notificationId": %d, "deliveryStatus": "FAILED"}}}
                        """.formatted(notificationId));
    }

    @Test
    @DisplayName("UT-BE-HEALTH-014 다른 회사·퇴사한 직원·없는 결과지는 404이고 열람 기록도 남기지 않는다")
    void hiddenSubmissionsAreNotFound() {
        long otherAssignment = support.insertOtherCompanyAssignment(year);
        long otherSubmission = support.insertSubmission(otherAssignment, employeeAccountId,
                "2026-12-17 05:00:00", "SUCCEEDED", "2026-11-20", "sample.pdf");
        long endedEmployeeId = support.employeeIdByEmail("employee2@teamwell.test");
        long endedSubmission = support.insertSubmission(support.regularAssignmentId(endedEmployeeId),
                support.accountIdByEmail("employee2@teamwell.test"), "2026-12-17 06:00:00", "SUCCEEDED",
                "2026-11-20", "sample.pdf");
        jdbc.update("UPDATE employees SET ended_at = NOW() WHERE id = ?", endedEmployeeId);
        int before = support.totalAccessLogCount();

        for (long id : new long[] {otherSubmission, endedSubmission, 999_999_999L}) {
            assertThat(get("/api/v1/exam-submissions/" + id)).as("detail " + id)
                    .hasStatus(HttpStatus.NOT_FOUND).bodyJson().isLenientlyEqualTo("""
                            {"error": {"code": "RESOURCE_NOT_FOUND"}}
                            """);
            assertThat(get("/api/v1/exam-submissions/" + id + "/pdf")).as("pdf " + id)
                    .hasStatus(HttpStatus.NOT_FOUND);
        }
        assertThat(support.totalAccessLogCount()).isEqualTo(before);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-015 원본 PDF를 보면 VIEW_PDF, 내려받으면 DOWNLOAD_PDF가 각각 기록된다")
    void pdfViewAndDownloadAreLoggedSeparately() {
        long submission = support.insertSubmission(assignmentId, employeeAccountId, "2026-12-17 05:00:00",
                "SUCCEEDED", "2026-11-20", "sample.pdf");

        MvcTestResult view = get("/api/v1/exam-submissions/" + submission + "/pdf");
        assertThat(view).hasStatus(HttpStatus.OK).hasContentType(MediaType.APPLICATION_PDF);
        assertThat(view.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION)).startsWith("inline");
        assertThat(view.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
        assertThat(view.getResponse().getContentAsByteArray()).startsWith("%PDF".getBytes(StandardCharsets.UTF_8));

        MvcTestResult download = get("/api/v1/exam-submissions/" + submission + "/pdf?download=true");
        assertThat(download).hasStatus(HttpStatus.OK);
        assertThat(download.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION)).startsWith("attachment");

        assertThat(support.accessLogCount(submission, "VIEW_PDF")).isEqualTo(1);
        assertThat(support.accessLogCount(submission, "DOWNLOAD_PDF")).isEqualTo(1);
        assertThat(support.accessLogCount(submission, "VIEW_RESULT")).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-016 PDF 파일을 읽지 못하면 500 INTERNAL_ERROR이고 내부 경로를 응답에 싣지 않는다")
    void missingPdfFileIsInternalError() {
        long submission = support.insertSubmission(assignmentId, employeeAccountId, "2026-12-17 05:00:00",
                "SUCCEEDED", "2026-11-20", "no-such-file.pdf");

        MvcTestResult result = get("/api/v1/exam-submissions/" + submission + "/pdf");

        assertThat(result).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "INTERNAL_ERROR"}}
                """);
        assertThat(new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8))
                .doesNotContain(PDF_DIR.toString(), "no-such-file");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-017 인사 담당자·임직원은 상세와 PDF 모두 403이고 로그인하지 않으면 401이다")
    void otherRolesAreForbidden() {
        long submission = support.insertSubmission(assignmentId, employeeAccountId, "2026-12-17 05:00:00",
                "SUCCEEDED", "2026-11-20", "sample.pdf");
        for (String email : new String[] {ExamSubmissionTestSupport.HR_EMAIL,
                ExamSubmissionTestSupport.EMPLOYEE_EMAIL}) {
            String token = support.login(email);
            for (String path : new String[] {"", "/pdf"}) {
                assertThat(mvc.get().uri("/api/v1/exam-submissions/" + submission + path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange())
                        .as(email + path).hasStatus(HttpStatus.FORBIDDEN);
            }
        }
        assertThat(mvc.get().uri("/api/v1/exam-submissions/" + submission).exchange())
                .hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(support.totalAccessLogCount()).isZero();
    }

    private MvcTestResult get(String path) {
        return mvc.get().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + healthToken).exchange();
    }

    private static Path createPdfDir() {
        try {
            Path dir = Files.createTempDirectory("teamwell-pdf-test");
            dir.toFile().deleteOnExit();
            return dir;
        } catch (IOException e) {
            throw new IllegalStateException("테스트용 PDF 폴더를 만들지 못했습니다.", e);
        }
    }
}
