package com.teamwell.backend.examsubmission;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 결과지 자동 읽기 테스트. MySQL이 필요하고, AI 서비스는 내 PC 안의 가짜 HTTP 서버로 바꿔 끼운다.
 * <p>
 * 실제로 커밋해야 확인할 수 있어 롤백에 기대지 않는다. 개발용 DB를 같이 쓰므로 이 테스트가 만든 ID만 처리하고,
 * 이 테스트만 쓰는 검진 건(1902년)을 만들고 끝나면 그 행만 지운다.
 */
@SpringBootTest
@ActiveProfiles("local")
class ExtractionServiceTest {

    private static final int TEST_EXAM_YEAR = 1902;
    private static final String PDF_KEY = "fake.pdf";
    private static final Duration AI_TIMEOUT = Duration.ofSeconds(2);
    private static final String SUCCEEDED_BODY = """
            {"status": "SUCCEEDED", "errorCode": null, "name": "테스트직원일", "examinedOn": "2026-11-20",
             "judgments": ["NORMAL_B"], "overallFinding": "가짜 소견",
             "items": [{"itemCode": "FBS", "itemName": "공복혈당", "numericValue": "110.5", "textValue": null,
                        "unit": "mg/dL", "referenceRange": "100미만"}]}
            """;

    @TempDir
    static Path pdfDir;

    private static HttpServer ai;
    private static ExecutorService aiThreads;
    private static final AtomicInteger aiCalls = new AtomicInteger();
    private static volatile int aiStatus;
    private static volatile String aiBody;
    private static volatile Duration aiDelay;

    @Autowired
    private ExtractionService service;

    @Autowired
    private ExamSubmissionRepository submissionRepository;

    @Autowired
    private ExamSubmissionJudgmentRepository judgmentRepository;

    @Autowired
    private ExamResultItemRepository resultItemRepository;

    @Autowired
    private PdfStorage pdfStorage;

    @Autowired
    private ExamSubmissionService examSubmissionService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private long assignmentId;
    private long accountId;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("teamwell.pdf.storage-dir", () -> pdfDir.toString());
        registry.add("teamwell.ai.base-url", () -> "http://127.0.0.1:" + ai.getAddress().getPort());
        registry.add("teamwell.ai.service-token", () -> "fake-service-token");
        registry.add("teamwell.extraction.timeout", AI_TIMEOUT::toString);
    }

    @BeforeAll
    static void startAi() throws IOException {
        Files.writeString(pdfDir.resolve(PDF_KEY), "%PDF-1.7 가짜");
        aiThreads = Executors.newCachedThreadPool();
        ai = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        ai.setExecutor(aiThreads);
        ai.createContext("/internal/extractions", exchange -> {
            try (exchange) {
                aiCalls.incrementAndGet();
                String received = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                boolean expected = received.equals("%PDF-1.7 가짜")
                        && "fake-service-token".equals(exchange.getRequestHeaders().getFirst("X-Service-Token"))
                        && "application/pdf".equals(exchange.getRequestHeaders().getFirst("Content-Type"));
                Thread.sleep(aiDelay);
                byte[] body = aiBody.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(expected ? aiStatus : 400, body.length);
                exchange.getResponseBody().write(body);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        ai.start();
    }

    @AfterAll
    static void stopAi() {
        ai.stop(0);
        aiThreads.shutdownNow();
    }

    @BeforeEach
    void setUp() {
        // 앞선 실행이 중간에 멈춰 남은 행이 있을 수 있어 먼저 지운다.
        cleanUp();
        aiCalls.set(0);
        aiStatus = 200;
        aiBody = SUCCEEDED_BODY;
        aiDelay = Duration.ZERO;
        Map<String, Object> account = jdbc.queryForMap("SELECT id, employee_id FROM accounts WHERE email = ?",
                ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        accountId = (Long) account.get("id");
        jdbc.update("INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no) "
                + "VALUES (?, ?, 'ADDITIONAL', 1)", account.get("employee_id"), TEST_EXAM_YEAR);
        assignmentId = jdbc.queryForObject("SELECT id FROM exam_assignments WHERE exam_year = ?", Long.class,
                TEST_EXAM_YEAR);
    }

    @AfterEach
    void cleanUp() {
        String mine = "(SELECT s.id FROM exam_submissions s JOIN exam_assignments a ON a.id = s.exam_assignment_id "
                + "WHERE a.exam_year = ?)";
        jdbc.update("DELETE FROM exam_submission_judgments WHERE exam_submission_id IN " + mine, TEST_EXAM_YEAR);
        jdbc.update("DELETE FROM exam_result_items WHERE exam_submission_id IN " + mine, TEST_EXAM_YEAR);
        jdbc.update("DELETE FROM exam_submissions WHERE exam_assignment_id IN "
                + "(SELECT id FROM exam_assignments WHERE exam_year = ?)", TEST_EXAM_YEAR);
        jdbc.update("DELETE FROM exam_assignments WHERE exam_year = ?", TEST_EXAM_YEAR);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-198 읽은 검진일·판정·수치가 저장되고 확인 대기가 된다")
    void savesExtractedValues() {
        long id = insertPending(PDF_KEY, Duration.ZERO, null);

        service.process(List.of(id));

        ExamSubmission saved = submissionRepository.findById(id).orElseThrow();
        assertThat(ReviewStatus.of(saved.getExtractionStatus(), null)).isEqualTo(ReviewStatus.PENDING_REVIEW);
        assertThat(saved.getExtractionStatus()).isEqualTo(ExtractionStatus.SUCCEEDED);
        assertThat(saved.getExtractionErrorCode()).isNull();
        assertThat(saved.getExaminedOn()).hasToString("2026-11-20");
        assertThat(saved.getOverallFinding()).isEqualTo("가짜 소견");
        assertThat(Duration.between(saved.getExtractedAt(), LocalDateTime.now(ZoneOffset.UTC)).abs())
                .isLessThan(Duration.ofMinutes(1));
        assertThat(judgmentRepository.findByExamSubmissionIdInOrderByIdAsc(List.of(id)))
                .extracting(ExamSubmissionJudgment::getJudgmentCode).containsExactly(JudgmentCode.NORMAL_B);
        assertThat(resultItemRepository.findByExamSubmissionIdOrderByIdAsc(id)).singleElement()
                .satisfies(item -> {
                    assertThat(item.getItemCode()).isEqualTo("FBS");
                    assertThat(item.getNumericValue()).isEqualByComparingTo("110.5");
                    assertThat(item.getUnit()).isEqualTo("mg/dL");
                    assertThat(item.getReferenceRange()).isEqualTo("100미만");
                });
    }

    @Test
    @DisplayName("UT-BE-HEALTH-199 읽기에 실패해도 확인 대기가 되고 실패 코드가 남는다")
    void failedExtractionWaitsForReview() {
        aiBody = "{\"status\": \"FAILED\", \"errorCode\": \"UNREADABLE\", \"judgments\": [], \"items\": []}";
        long id = insertPending(PDF_KEY, Duration.ZERO, null);

        service.process(List.of(id));

        ExamSubmission saved = submissionRepository.findById(id).orElseThrow();
        assertThat(ReviewStatus.of(saved.getExtractionStatus(), null)).isEqualTo(ReviewStatus.PENDING_REVIEW);
        assertThat(saved.getExtractedAt()).isNotNull();
        assertFailed(id, "UNREADABLE");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-200 같은 결과지를 두 번 집어도 한 번만 처리한다")
    void processesOnceWhenClaimedTwice() throws Exception {
        aiDelay = Duration.ofMillis(500);
        long id = insertPending(PDF_KEY, Duration.ZERO, null);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executor.submit(() -> service.process(List.of(id)));
            Future<?> second = executor.submit(() -> service.process(List.of(id)));
            first.get(30, TimeUnit.SECONDS);
            second.get(30, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertThat(aiCalls).hasValue(1);
        assertThat(status(id)).isEqualTo("SUCCEEDED");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-201 AI 서비스에 연결되지 않으면 10분 전에는 다시 기다리고, 지나면 실패로 넘긴다")
    void retriesUntilTenMinutesWhenUnavailable() throws IOException {
        long recent = insertPending(PDF_KEY, Duration.ofMinutes(9), null);
        for (int unavailable : new int[] {401, 503}) {
            aiStatus = unavailable;
            service.process(List.of(recent));
            assertThat(status(recent)).isEqualTo("PENDING");
        }

        ExtractionService disconnected = new ExtractionService(submissionRepository, judgmentRepository,
                resultItemRepository, pdfStorage,
                new ExtractionClient("http://127.0.0.1:" + closedPort(), "fake-service-token", AI_TIMEOUT),
                transactionTemplate);
        long old = insertPending(PDF_KEY, Duration.ofMinutes(11), null);
        disconnected.process(List.of(recent, old));

        assertThat(status(recent)).isEqualTo("PENDING");
        assertFailed(old, "AI_UNAVAILABLE");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-202 응답 시간이 넘으면 TIMEOUT으로 넘긴다")
    void failsWithTimeout() {
        aiDelay = AI_TIMEOUT.plusSeconds(1);
        long id = insertPending(PDF_KEY, Duration.ZERO, null);

        service.process(List.of(id));

        assertFailed(id, "TIMEOUT");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-203 한 건이 실패해도 다음 건을 처리한다")
    void continuesAfterFailure() {
        long missingFile = insertPending("missing.pdf", Duration.ZERO, null);
        long next = insertPending(PDF_KEY, Duration.ZERO, null);

        service.process(List.of(missingFile, next));

        assertFailed(missingFile, "INTERNAL_ERROR");
        assertThat(status(next)).isEqualTo("SUCCEEDED");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-204 읽다가 멈춘 결과지를 다시 대기로 돌린다")
    void requeuesInterrupted() {
        long id = insertPending(PDF_KEY, Duration.ZERO, null);
        jdbc.update("UPDATE exam_submissions SET extraction_status = 'PROCESSING' WHERE id = ?", id);

        // 모든 PROCESSING 행을 바꾸는 작업이라 개발용 DB에 남지 않게 되돌린다.
        transactionTemplate.executeWithoutResult(tx -> {
            tx.setRollbackOnly();
            service.requeueInterrupted();
            assertThat(status(id)).isEqualTo("PENDING");
        });
    }

    @Test
    @DisplayName("UT-BE-HEALTH-205 저장 중 오류가 나면 일부만 남지 않고 INTERNAL_ERROR로 끝난다")
    void rollsBackPartialResult() {
        // 단위가 DB 칸(30자)보다 길어 판정까지 저장한 뒤 수치 저장에서 실패한다.
        aiBody = SUCCEEDED_BODY.replace("mg/dL", "가".repeat(31));
        long id = insertPending(PDF_KEY, Duration.ZERO, null);

        service.process(List.of(id));

        assertFailed(id, "INTERNAL_ERROR");
        ExamSubmission saved = submissionRepository.findById(id).orElseThrow();
        assertThat(saved.getExaminedOn()).isNull();
        assertThat(saved.getOverallFinding()).isNull();
        assertThat(judgmentRepository.findByExamSubmissionIdInOrderByIdAsc(List.of(id))).isEmpty();
        assertThat(resultItemRepository.findByExamSubmissionIdOrderByIdAsc(id)).isEmpty();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-206 직원이 적은 검진일은 바뀌지 않는다")
    void keepsExaminedOnFromEmployee() {
        long id = insertPending(PDF_KEY, Duration.ZERO, "2026-11-01");

        service.process(List.of(id));

        assertThat(status(id)).isEqualTo("SUCCEEDED");
        assertThat(submissionRepository.findById(id).orElseThrow().getExaminedOn()).hasToString("2026-11-01");
    }

    @ParameterizedTest(name = "UT-BE-HEALTH-207 [{index}] {0}")
    @CsvSource(quoteCharacter = '\'', value = {"'\"다른사람\"', NAME_MISMATCH", "'null', NAME_NOT_FOUND"})
    @DisplayName("UT-BE-HEALTH-207 이름이 다르거나 없으면 확인 필요가 되고, 직원 응답에는 코드가 나가지 않는다")
    void flagsNameForReviewerOnly(String name, String errorCode) {
        aiBody = SUCCEEDED_BODY.replace("\"테스트직원일\"", name);
        long id = insertPending(PDF_KEY, Duration.ZERO, null);

        service.process(List.of(id));

        ExamSubmission saved = submissionRepository.findById(id).orElseThrow();
        assertThat(saved.getExtractionStatus()).isEqualTo(ExtractionStatus.SUCCEEDED);
        assertThat(saved.getExtractionErrorCode()).isEqualTo(errorCode);
        assertThat(examSubmissionService.needsCheck(saved, List.of(JudgmentCode.NORMAL_B),
                ReviewStatus.PENDING_REVIEW)).isTrue();
        assertThat(MyExamSubmissionStatusResponse.from(saved, null).extraction().errorCode()).isNull();
    }

    private long insertPending(String pdfKey, Duration age, String examinedOn) {
        String submittedAt = LocalDateTime.now(ZoneOffset.UTC).minus(age)
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        return transactionTemplate.execute(tx -> {
            jdbc.update("""
                    INSERT INTO exam_submissions (exam_assignment_id, submitted_by_account_id, pdf_storage_key,
                        original_filename, file_size_bytes, examined_on, submitted_at)
                    VALUES (?, ?, ?, '결과지(가짜).pdf', 1000, ?, ?)
                    """, assignmentId, accountId, pdfKey, examinedOn, submittedAt);
            return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        });
    }

    private String status(long id) {
        return jdbc.queryForObject("SELECT extraction_status FROM exam_submissions WHERE id = ?", String.class, id);
    }

    private void assertFailed(long id, String errorCode) {
        assertThat(status(id)).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT extraction_error_code FROM exam_submissions WHERE id = ?",
                String.class, id)).isEqualTo(errorCode);
    }

    private static int closedPort() throws IOException {
        try (var socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }
}
