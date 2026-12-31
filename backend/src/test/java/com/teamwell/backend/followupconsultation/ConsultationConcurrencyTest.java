package com.teamwell.backend.followupconsultation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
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
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.teamwell.backend.auth.LoginRequest;
import tools.jackson.databind.ObjectMapper;

/**
 * 같은 상담을 동시에 완료·취소해도 한 번만 처리되는지 확인한다(UT-BE-HEALTH-184).
 * 실제 스레드가 각자 커밋해야 해서 데이터가 DB에 남으므로, 표시(MARKER)를 단 행만 시작 전과 끝난 뒤에 지운다.
 * MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class ConsultationConcurrencyTest {

    private static final String MARKER = "동시 상담 테스트(가짜)";
    private static final String MARKER_FILE = "동시상담테스트(가짜).pdf";
    private static final String HEALTH_EMAIL = "health@teamwell.test";
    private static final String EMPLOYEE_EMAIL = "employee2@teamwell.test";
    private static final String SEED_PASSWORD = "teamwell-local-pass";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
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
        jdbc.update("DELETE FROM follow_up_consultations WHERE follow_up_case_id IN (" + markedCases + ")");
        String markedSubmissions = "SELECT id FROM (SELECT id FROM exam_submissions WHERE original_filename = '"
                + MARKER_FILE + "') AS marked_submissions";
        jdbc.update("DELETE FROM follow_up_cases WHERE designation_reason = '" + MARKER + "'");
        jdbc.update("DELETE FROM exam_submissions WHERE id IN (" + markedSubmissions + ")");
    }

    private String login() {
        MvcTestResult result = mvc.post().uri("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .header("X-CSRF-Protection", "1")
                .content(objectMapper.writeValueAsString(new LoginRequest(HEALTH_EMAIL, SEED_PASSWORD))).exchange();
        assertThat(result).hasStatusOk();
        return objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("data").path("accessToken")
                .asString();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-184 같은 상담을 동시에 완료·취소하면 하나만 성공하고 나머지는 409다")
    void concurrentChangeSucceedsOnce() throws Exception {
        String token = login();
        long healthAccountId = id("SELECT id FROM accounts WHERE email = ?", HEALTH_EMAIL);
        long employeeAccountId = id("SELECT id FROM accounts WHERE email = ?", EMPLOYEE_EMAIL);
        long employeeId = id("SELECT id FROM employees WHERE work_email = ?", EMPLOYEE_EMAIL);
        long assignmentId = id("SELECT id FROM exam_assignments WHERE employee_id = ? AND exam_type = 'REGULAR'",
                employeeId);
        jdbc.update("""
                INSERT INTO exam_submissions (exam_assignment_id, submitted_by_account_id, pdf_storage_key,
                    original_filename, file_size_bytes, examined_on, extraction_status, submitted_at)
                VALUES (?, ?, 'sample.pdf', ?, 1000, '2026-11-20', 'SUCCEEDED', '2026-12-01 01:00:00')
                """, assignmentId, employeeAccountId, MARKER_FILE);
        long submissionId = id("SELECT id FROM exam_submissions WHERE original_filename = ?", MARKER_FILE);
        jdbc.update("INSERT INTO follow_up_cases (exam_assignment_id, exam_submission_id, employee_id, "
                + "designated_by_account_id, status, designation_reason) VALUES (?, ?, ?, ?, 'IN_PROGRESS', ?)",
                assignmentId, submissionId, employeeId, healthAccountId, MARKER);
        long caseId = id("SELECT id FROM follow_up_cases WHERE designation_reason = ?", MARKER);
        jdbc.update("INSERT INTO follow_up_consultations (follow_up_case_id, scheduled_at, location, "
                + "created_by_account_id) VALUES (?, '2099-01-05 05:00:00', '장소(가짜)', ?)", caseId, healthAccountId);
        long consultationId = id("SELECT id FROM follow_up_consultations WHERE follow_up_case_id = ?", caseId);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        List<Integer> statuses = new ArrayList<>();
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (String json : new String[] {"{\"status\":\"COMPLETED\",\"memo\":\"확인(가짜)\"}",
                    "{\"status\":\"CANCELED\"}"}) {
                Callable<Integer> request = () -> {
                    ready.countDown();
                    assertThat(go.await(10, TimeUnit.SECONDS)).isTrue();
                    MvcTestResult result = mvc.patch().uri("/api/v1/follow-up-consultations/" + consultationId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
                    return result.getResponse().getStatus();
                };
                futures.add(executor.submit(request));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            for (Future<Integer> future : futures) {
                statuses.add(future.get(60, TimeUnit.SECONDS));
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(jdbc.queryForObject("SELECT (completed_at IS NULL) <> (canceled_at IS NULL) "
                + "FROM follow_up_consultations WHERE id = ?", Boolean.class, consultationId)).isTrue();
    }

    private long id(String sql, Object arg) {
        return jdbc.queryForObject(sql, Long.class, arg);
    }
}
