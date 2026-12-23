package com.teamwell.backend.examreminder;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.teamwell.backend.followupdraft.DraftTestConfig;

/**
 * 자동 재안내가 실제 트랜잭션에서 동시에 두 번 돌아도 한 번만 보내는지 확인한다. MySQL이 필요하다. 모든 값은 가짜다(COM-08).
 * <p>
 * 커밋되는 데이터가 필요해 표시(MARKER)를 달고 끝나면 지운다. 개발자가 만든 다른 건에는 알림이 가지 않도록
 * 기한과 실행 시각을 2000년으로 둔다.
 */
@SpringBootTest
@ActiveProfiles("local")
@Import(DraftTestConfig.class)
class ExamReminderConcurrencyTest {

    private static final String MARKER = "자동 재안내 테스트(가짜)";
    private static final String MARKER_FILE = "자동재안내테스트(가짜).pdf";
    // 2000-01-04(화) 오전 9시(한국).
    private static final Instant NOW = Instant.parse("2000-01-04T00:00:00Z");

    @Autowired
    private ExamReminderService examReminderService;

    @Autowired
    private JdbcTemplate jdbc;

    private long employeeId;

    @BeforeEach
    void setUp() {
        employeeId = jdbc.queryForObject("SELECT id FROM employees WHERE work_email = 'employee2@teamwell.test'",
                Long.class);
        cleanUp();
    }

    @AfterEach
    void tearDown() {
        cleanUp();
    }

    /** 표시가 붙은 사후관리 건과 거기서 파생된 행만, 외래키 순서대로 지운다. */
    private void cleanUp() {
        String markedCases = "SELECT id FROM (SELECT id FROM follow_up_cases WHERE designation_reason = '" + MARKER
                + "') AS marked_cases";
        String markedExams = "SELECT id FROM (SELECT id FROM exam_assignments WHERE source_follow_up_case_id IN ("
                + markedCases + ")) AS marked_exams";
        jdbc.update("DELETE FROM notification_deliveries WHERE notification_id IN "
                + "(SELECT id FROM notifications WHERE exam_assignment_id IN (" + markedExams + "))");
        jdbc.update("DELETE FROM notifications WHERE exam_assignment_id IN (" + markedExams + ")");
        jdbc.update("DELETE FROM exam_assignments WHERE exam_type = 'ADDITIONAL' "
                + "AND source_follow_up_case_id IN (" + markedCases + ")");
        String markedSubmissions = "SELECT id FROM (SELECT id FROM exam_submissions WHERE original_filename = '"
                + MARKER_FILE + "') AS marked_submissions";
        jdbc.update("DELETE FROM follow_up_cases WHERE designation_reason = '" + MARKER + "'");
        jdbc.update("DELETE FROM exam_submission_reviews WHERE exam_submission_id IN (" + markedSubmissions + ")");
        jdbc.update("DELETE FROM exam_submission_judgments WHERE exam_submission_id IN (" + markedSubmissions + ")");
        jdbc.update("DELETE FROM exam_submissions WHERE original_filename = '" + MARKER_FILE + "'");
    }

    private long insertOverdueExam() {
        long healthAccountId = jdbc.queryForObject(
                "SELECT id FROM accounts WHERE email = 'health@teamwell.test'", Long.class);
        long employeeAccountId = jdbc.queryForObject(
                "SELECT id FROM accounts WHERE email = 'employee2@teamwell.test'", Long.class);
        long assignmentId = jdbc.queryForObject(
                "SELECT id FROM exam_assignments WHERE employee_id = ? AND exam_type = 'REGULAR'", Long.class,
                employeeId);

        jdbc.update("""
                INSERT INTO exam_submissions (exam_assignment_id, submitted_by_account_id, pdf_storage_key,
                    original_filename, file_size_bytes, examined_on, extraction_status, overall_finding, submitted_at)
                VALUES (?, ?, 'sample.pdf', ?, 1000, '2026-11-20', 'SUCCEEDED', '예시 소견', '2026-12-01 01:00:00')
                """, assignmentId, employeeAccountId, MARKER_FILE);
        long submissionId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("INSERT INTO exam_submission_judgments (exam_submission_id, judgment_code) "
                + "VALUES (?, 'GENERAL_DISEASE_SUSPECTED')", submissionId);
        jdbc.update("INSERT INTO exam_submission_reviews (exam_submission_id, reviewer_account_id, action) "
                + "VALUES (?, ?, 'APPROVED')", submissionId, healthAccountId);
        jdbc.update("INSERT INTO follow_up_cases (exam_assignment_id, exam_submission_id, employee_id, "
                + "designated_by_account_id, assigned_to_account_id, status, designation_reason) "
                + "VALUES (?, ?, ?, ?, ?, 'IN_PROGRESS', ?)", assignmentId, submissionId, employeeId, healthAccountId,
                healthAccountId, MARKER);
        long caseId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no, "
                + "source_follow_up_case_id, due_on) SELECT employee_id, exam_year, 'ADDITIONAL', 90, ?, '2000-01-03' "
                + "FROM exam_assignments WHERE id = ?", caseId, assignmentId);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-197 자동 재안내가 동시에 두 번 돌아도 알림과 발송 기록은 하나다")
    void concurrentRunsSendOnce() throws Exception {
        long assignmentId = insertOverdueExam();
        CountDownLatch go = new CountDownLatch(1);
        Runnable run = () -> {
            try {
                go.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            examReminderService.sendAutomaticReminders(NOW);
        };

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<?>> futures = List.of(executor.submit(run), executor.submit(run));
            go.countDown();
            for (Future<?> future : futures) {
                future.get(60, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE exam_assignment_id = ?",
                Integer.class, assignmentId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notification_deliveries d JOIN notifications n "
                + "ON n.id = d.notification_id WHERE n.exam_assignment_id = ?", Integer.class, assignmentId))
                .isEqualTo(1);
    }
}
