package com.teamwell.backend.examsubmission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/**
 * 결과지 동시 제출과, 저장이 취소됐을 때의 파일 정리(API-EMP-005) 테스트. MySQL이 필요하다.
 * <p>
 * 실제로 커밋해야 확인할 수 있어 롤백에 기대지 않는다. 이 테스트만 쓰는 검진 건(1901년)을 만들고 끝나면 그 행만 지운다.
 */
@SpringBootTest
@ActiveProfiles("local")
class MyExamSubmissionTransactionTest {

    private static final int TEST_EXAM_YEAR = 1901;
    private static final Duration LOCK_WAIT = Duration.ofSeconds(2);

    @TempDir
    static Path pdfDir;

    @DynamicPropertySource
    static void pdfStorageDir(DynamicPropertyRegistry registry) {
        registry.add("teamwell.pdf.storage-dir", () -> pdfDir.toString());
    }

    @Autowired
    private MyExamSubmissionService service;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Value("${teamwell.exam-submission.consent-policy-version}")
    private String consentVersion;

    private AuthenticatedAccount principal;
    private long assignmentId;

    @BeforeEach
    void setUp() {
        // 앞선 실행이 중간에 멈춰 남은 행이 있을 수 있어 먼저 지운다.
        cleanUp();
        var account = jdbc.queryForMap("""
                SELECT a.id AS account_id, e.id AS employee_id
                FROM accounts a JOIN employees e ON e.id = a.employee_id WHERE a.email = ?
                """, ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        long employeeId = (Long) account.get("employee_id");
        principal = new AuthenticatedAccount((Long) account.get("account_id"), 1L, AccountRole.EMPLOYEE);
        jdbc.update("INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no) "
                + "VALUES (?, ?, 'ADDITIONAL', 1)", employeeId, TEST_EXAM_YEAR);
        assignmentId = jdbc.queryForObject(
                "SELECT id FROM exam_assignments WHERE employee_id = ? AND exam_year = ?", Long.class, employeeId,
                TEST_EXAM_YEAR);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM exam_submissions WHERE exam_assignment_id IN "
                + "(SELECT id FROM exam_assignments WHERE exam_year = ?)", TEST_EXAM_YEAR);
        jdbc.update("DELETE FROM exam_assignments WHERE exam_year = ?", TEST_EXAM_YEAR);
    }

    @Test
    @DisplayName("UT-BE-EMP-022 같은 검진 건에 동시에 두 번 내면 한 번만 접수되고 나머지는 409, 파일도 하나만 남는다")
    void concurrentSubmissionIsAcceptedOnce() throws Exception {
        long before = fileCount();
        Callable<String> request = () -> {
            try {
                service.submit(principal, assignmentId, command());
                return "ACCEPTED";
            } catch (BusinessException e) {
                return e.getErrorCode().name();
            }
        };

        List<Future<String>> futures = new ArrayList<>();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            // 검진 건을 먼저 잠가 두 요청이 모두 잠금 앞에서 기다리게 한 뒤 놓아준다.
            // 두 요청의 트랜잭션이 확실히 겹쳐야 이중 제출을 막는지 확인할 수 있다.
            transactionTemplate.executeWithoutResult(status -> {
                jdbc.queryForList("SELECT id FROM exam_assignments WHERE id = ? FOR UPDATE", assignmentId);
                futures.add(executor.submit(request));
                futures.add(executor.submit(request));
                sleep(LOCK_WAIT);
            });

            assertThat(List.of(futures.get(0).get(30, TimeUnit.SECONDS), futures.get(1).get(30, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("ACCEPTED", ErrorCode.INVALID_STATE.name());
        } finally {
            executor.shutdownNow();
        }
        assertThat(submissionCount()).isEqualTo(1);
        assertThat(fileCount()).isEqualTo(before + 1);
    }

    @Test
    @DisplayName("UT-BE-EMP-023 DB 저장이 취소되면 저장했던 파일을 지운다")
    void deletesFileWhenRolledBack() throws IOException {
        long before = fileCount();

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            service.submit(principal, assignmentId, command());
            assertThat(pdfDir).isNotEmptyDirectory();
            throw new IllegalStateException("DB 저장 실패(가짜)");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(submissionCount()).isZero();
        assertThat(fileCount()).isEqualTo(before);
    }

    @Test
    @DisplayName("UT-BE-EMP-066 사진 제출도 DB 저장이 취소되면 합친 PDF를 지운다")
    void deletesMergedPdfWhenRolledBack() throws IOException {
        long before = fileCount();
        var photos = List.<MultipartFile>of(FakePhotos.jpeg(10, 10, Color.RED));

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            service.submit(principal, assignmentId,
                    new MyExamSubmissionService.SubmitCommand(null, photos, null, consentVersion));
            assertThat(pdfDir).isNotEmptyDirectory();
            throw new IllegalStateException("DB 저장 실패(가짜)");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(submissionCount()).isZero();
        assertThat(fileCount()).isEqualTo(before);
    }

    private MyExamSubmissionService.SubmitCommand command() {
        var file = new MockMultipartFile("file", "가짜.pdf", "application/pdf",
                "%PDF-1.7 가짜".getBytes(StandardCharsets.UTF_8));
        return new MyExamSubmissionService.SubmitCommand(file, null, null, consentVersion);
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private int submissionCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM exam_submissions WHERE exam_assignment_id = ?",
                Integer.class, assignmentId);
    }

    private long fileCount() throws IOException {
        try (Stream<Path> files = Files.list(pdfDir)) {
            return files.count();
        }
    }
}
