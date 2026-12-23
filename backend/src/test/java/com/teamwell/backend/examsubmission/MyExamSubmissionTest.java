package com.teamwell.backend.examsubmission;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Stream;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 결과 PDF 제출·재제출(API-EMP-005) 테스트. MySQL이 필요하다.
 * 테스트마다 트랜잭션을 되돌리므로 넣은 가짜 데이터는 남지 않는다. 모든 값은 명백한 가짜다(COM-08).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class MyExamSubmissionTest {

    private static final int MAX_BYTES = 10_485_760;

    @TempDir
    static Path pdfDir;

    @DynamicPropertySource
    static void pdfStorageDir(DynamicPropertyRegistry registry) {
        registry.add("teamwell.pdf.storage-dir", () -> pdfDir.toString());
    }

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EntityManager entityManager;

    @Value("${teamwell.exam-submission.consent-policy-version}")
    private String consentVersion;

    private ExamSubmissionTestSupport support;
    private String token;
    private long accountId;
    private long assignmentId;
    private int consentedCountBefore;

    @BeforeEach
    void setUp() {
        support = new ExamSubmissionTestSupport(mvc, jdbc, objectMapper);
        token = support.login(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        accountId = support.accountIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        assignmentId = insertAssignment(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        consentedCountBefore = consentedCount();
    }

    @Test
    @DisplayName("UT-BE-EMP-011 동의하고 PDF를 처음 내면 202 PENDING으로 접수하고 동의 버전·시각과 파일을 저장한다")
    void firstSubmissionIsAccepted() throws IOException {
        byte[] content = pdfBytes(2000);
        String examinedOn = LocalDate.now(ZoneId.of("Asia/Seoul")).toString();

        MvcTestResult result = submit(pdf("C:\\가짜폴더\\결과지(가짜).pdf", content),
                Map.of("consentAgreed", "true", "consentPolicyVersion", consentVersion, "examinedOn", examinedOn));

        assertThat(result).hasStatus(HttpStatus.ACCEPTED);
        JsonNode data = body(result).path("data");
        assertThat(data.path("assignmentId").asLong()).isEqualTo(assignmentId);
        assertThat(data.path("originalFilename").asString()).isEqualTo("결과지(가짜).pdf");
        assertThat(data.path("fileSizeBytes").asLong()).isEqualTo(2000);
        assertThat(data.path("extractionStatus").asString()).isEqualTo("PENDING");
        assertThat(data.path("submittedAt").asString()).endsWith("Z");

        Map<String, Object> row = jdbc.queryForMap("SELECT * FROM exam_submissions WHERE id = ?",
                data.path("submissionId").asLong());
        assertThat(row.get("submitted_by_account_id")).isEqualTo(accountId);
        assertThat(row.get("consent_policy_version")).isEqualTo(consentVersion);
        assertThat(row.get("consented_at")).isNotNull();
        assertThat(row.get("examined_on")).hasToString(examinedOn);
        assertThat(Files.readAllBytes(pdfDir.resolve((String) row.get("pdf_storage_key")))).isEqualTo(content);
        assertThat(jdbc.queryForObject("SELECT attendance_status FROM exam_assignments WHERE id = ?", String.class,
                assignmentId)).isEqualTo("NOT_EXAMINED");
    }

    @ParameterizedTest(name = "UT-BE-EMP-012 [{index}] {0}")
    @ValueSource(strings = {"false", "missing"})
    @DisplayName("UT-BE-EMP-012 동의하지 않았거나 동의 값이 없으면 400이고 파일도 제출 행도 만들지 않는다")
    void rejectsWithoutConsent(String consent) throws IOException {
        Map<String, String> params = consent.equals("missing")
                ? Map.of("consentPolicyVersion", consentVersion)
                : Map.of("consentAgreed", consent, "consentPolicyVersion", consentVersion);

        assertRejected(submit(pdf(), params), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
    }

    @Test
    @DisplayName("UT-BE-EMP-013 동의문 버전이 다르면 409 CONSENT_VERSION_MISMATCH이고 아무것도 저장하지 않는다")
    void rejectsOldConsentVersion() throws IOException {
        assertRejected(submit(pdf(), Map.of("consentAgreed", "true", "consentPolicyVersion", "old-version")),
                HttpStatus.CONFLICT, "CONSENT_VERSION_MISMATCH");
    }

    @Test
    @DisplayName("UT-BE-EMP-014 파일이 없거나 비었거나 검진일이 미래·잘못된 형식이면 400")
    void rejectsInvalidInput() throws IOException {
        assertRejected(submit(null, consent()), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertRejected(submit(pdf("empty.pdf", new byte[0]), consent()), HttpStatus.BAD_REQUEST,
                "VALIDATION_FAILED");
        String tomorrow = LocalDate.now(ZoneId.of("Asia/Seoul")).plusDays(1).toString();
        for (String examinedOn : new String[] {tomorrow, "2026-99-99"}) {
            assertRejected(submit(pdf(), Map.of("consentAgreed", "true", "consentPolicyVersion", consentVersion,
                    "examinedOn", examinedOn)), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        }
    }

    @Test
    @DisplayName("UT-BE-EMP-015 10,485,760바이트는 받고 1바이트라도 넘으면 413 FILE_TOO_LARGE")
    void checksSizeBoundary() throws IOException {
        assertRejected(submit(pdf("big.pdf", pdfBytes(MAX_BYTES + 1)), consent()), HttpStatus.CONTENT_TOO_LARGE,
                "FILE_TOO_LARGE");
        assertThat(submit(pdf("max.pdf", pdfBytes(MAX_BYTES)), consent())).hasStatus(HttpStatus.ACCEPTED);
    }

    @Test
    @DisplayName("UT-BE-EMP-016 형식 이름이나 파일 앞부분이 PDF가 아니면 415 UNSUPPORTED_MEDIA_TYPE")
    void rejectsNonPdf() throws IOException {
        assertRejected(submit(new MockMultipartFile("file", "a.png", "image/png", pdfBytes(100)), consent()),
                HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE");
        assertRejected(submit(pdf("fake.pdf", "PDF가 아닌 내용".getBytes(StandardCharsets.UTF_8)), consent()),
                HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE");
    }

    @ParameterizedTest(name = "UT-BE-EMP-017 [{index}] {0} {1}")
    @CsvSource({"PENDING,", "PROCESSING,", "SUCCEEDED,", "SUCCEEDED,APPROVED", "SUCCEEDED,APPROVAL_REVOKED",
            "FAILED,APPROVED", "FAILED,APPROVAL_REVOKED"})
    @DisplayName("UT-BE-EMP-017 추출 중·검수 대기(승인 취소 포함)·승인 상태에서 다시 내면 409 INVALID_STATE")
    void rejectsResubmissionInProgress(String extractionStatus, String reviewAction) throws IOException {
        insertPrevious(extractionStatus, reviewAction);

        assertRejected(submit(pdf(), consent()), HttpStatus.CONFLICT, "INVALID_STATE");
    }

    @ParameterizedTest(name = "UT-BE-EMP-018 [{index}] {0} {1}")
    @CsvSource({"SUCCEEDED,REJECTED", "FAILED,REJECTED", "FAILED,"})
    @DisplayName("UT-BE-EMP-018 반려되거나 추출에 실패한 건은 새 행으로 다시 내고 이전 제출은 남는다")
    void acceptsResubmission(String extractionStatus, String reviewAction) {
        long previousId = insertPrevious(extractionStatus, reviewAction);

        MvcTestResult result = submit(pdf(), consent());

        assertThat(result).hasStatus(HttpStatus.ACCEPTED);
        assertThat(body(result).path("data").path("submissionId").asLong()).isNotEqualTo(previousId);
        assertThat(submissionCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("UT-BE-EMP-019 다른 사람의 일정과 없는 일정은 404 RESOURCE_NOT_FOUND")
    void hidesOthers() throws IOException {
        long othersId = support.regularAssignmentId(support.employeeIdByEmail("employee2@teamwell.test"));

        assertRejected(submit(othersId, pdf(), consent(), token), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
        assertRejected(submit(999_999_999L, pdf(), consent(), token), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
    }

    @Test
    @DisplayName("UT-BE-EMP-020 보건 담당자도 본인 결과지를 낸다")
    void healthManagerSubmitsOwn() {
        long ownId = insertAssignment(ExamSubmissionTestSupport.HEALTH_EMAIL);

        assertThat(submit(ownId, pdf(), consent(), support.login(ExamSubmissionTestSupport.HEALTH_EMAIL)))
                .hasStatus(HttpStatus.ACCEPTED);
    }

    @Test
    @DisplayName("UT-BE-EMP-021 운영자·퇴사자는 403, 로그인하지 않으면 401")
    void requiresAffiliation() throws IOException {
        assertRejected(submit(assignmentId, pdf(), consent(), support.login("operator@teamwell.test")),
                HttpStatus.FORBIDDEN, "FORBIDDEN");
        assertRejected(submit(assignmentId, pdf(), consent(), null), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");

        jdbc.update("UPDATE employees SET ended_at = NOW() WHERE work_email = ?",
                ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        entityManager.flush();
        entityManager.clear();   // JdbcTemplate으로 바꾼 값을 JPA가 다시 읽게 한다
        assertRejected(submit(pdf(), consent()), HttpStatus.FORBIDDEN, "FORBIDDEN");
    }

    /** 화면에서 직접 내 본 결과지가 DB에 있어도 영향이 없게, 테스트만 쓰는 검진 건을 만든다. */
    private long insertAssignment(String email) {
        jdbc.update("INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no) "
                + "VALUES (?, 1902, 'ADDITIONAL', 1)", support.employeeIdByEmail(email));
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    /** 이 API로 낸 결과지 수. insertPrevious로 넣은 결과지는 동의 시각이 없어 세지 않는다. */
    private int consentedCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM exam_submissions WHERE consented_at IS NOT NULL",
                Integer.class);
    }

    private long insertPrevious(String extractionStatus, String reviewAction) {
        long id = support.insertSubmission(assignmentId, accountId, "2026-01-02 01:00:00", extractionStatus, null,
                "previous.pdf");
        if (reviewAction != null) {
            support.insertReview(id, support.accountIdByEmail(ExamSubmissionTestSupport.HEALTH_EMAIL), reviewAction,
                    reviewAction.equals("APPROVED") ? null : "예시 사유");
        }
        return id;
    }

    /** 오류 코드를 확인하고, 이 요청으로 파일이나 제출 행이 늘지 않았는지 본다. */
    private void assertRejected(MvcTestResult result, HttpStatus status, String code) throws IOException {
        assertThat(result).hasStatus(status);
        assertThat(body(result).path("error").path("code").asString()).isEqualTo(code);
        assertThat(consentedCount()).isEqualTo(consentedCountBefore);
        try (Stream<Path> files = Files.list(pdfDir)) {
            assertThat(files).isEmpty();
        }
    }

    private int submissionCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM exam_submissions WHERE exam_assignment_id = ?",
                Integer.class, assignmentId);
    }

    private Map<String, String> consent() {
        return Map.of("consentAgreed", "true", "consentPolicyVersion", consentVersion);
    }

    private static MockMultipartFile pdf() {
        return pdf("result.pdf", pdfBytes(1000));
    }

    private static MockMultipartFile pdf(String filename, byte[] content) {
        return new MockMultipartFile("file", filename, "application/pdf", content);
    }

    /** 앞부분만 PDF 모양인 가짜 파일. */
    private static byte[] pdfBytes(int size) {
        return Arrays.copyOf("%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII), size);
    }

    private MvcTestResult submit(MockMultipartFile file, Map<String, String> params) {
        return submit(assignmentId, file, params, token);
    }

    private MvcTestResult submit(long targetId, MockMultipartFile file, Map<String, String> params,
            String accessToken) {
        var request = mvc.post().uri("/api/v1/employees/me/exam-assignments/" + targetId + "/submissions")
                .multipart();
        if (file != null) {
            request.file(file);
        }
        params.forEach(request::param);
        if (accessToken != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        }
        return request.exchange();
    }

    private JsonNode body(MvcTestResult result) {
        return objectMapper.readTree(result.getResponse().getContentAsByteArray());
    }
}
