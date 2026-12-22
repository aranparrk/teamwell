package com.teamwell.backend.followupguidance;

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
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.teamwell.backend.auth.LoginRequest;
import com.teamwell.backend.followupdraft.DraftTestConfig;
import com.teamwell.backend.followupdraft.FakeNotificationDispatcher;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 같은 사후관리 건에 안내를 동시에 두 번 보내도 추가검진은 한 번만 만들어지는지 확인한다(UT-BE-HEALTH-120).
 * <p>
 * 실제 스레드 두 개가 각자 트랜잭션을 커밋해야 해서, 다른 테스트와 달리 롤백에 기대지 않고 데이터가 DB에 남는다.
 * 그래서 이 테스트가 만든 행에는 표시(MARKER)를 달고, 시작 전과 끝난 뒤(실패해도) 표시가 붙은 행만 지운다.
 * 개발자가 직접 만든 다른 데이터는 지우지 않는다. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Import(DraftTestConfig.class)
class FollowUpGuidanceConcurrencyTest {

    private static final String MARKER = "동시 발송 테스트(가짜)";
    private static final String MARKER_FILE = "동시발송테스트(가짜).pdf";
    private static final String HEALTH_EMAIL = "health@teamwell.test";
    private static final String EMPLOYEE_EMAIL = "employee2@teamwell.test";
    private static final String SEED_PASSWORD = "teamwell-local-pass";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FakeNotificationDispatcher fakeDispatcher;

    private long employeeId;

    @BeforeEach
    void setUp() {
        fakeDispatcher.reset();
        employeeId = jdbc.queryForObject("SELECT id FROM employees WHERE work_email = ?", Long.class,
                EMPLOYEE_EMAIL);
        // 앞선 실행이 중간에 멈춰 표시가 붙은 행이 남았을 수 있어 먼저 지운다.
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
        jdbc.update("DELETE FROM notification_deliveries WHERE notification_id IN "
                + "(SELECT id FROM notifications WHERE follow_up_case_id IN (" + markedCases + "))");
        jdbc.update("DELETE FROM notifications WHERE follow_up_case_id IN (" + markedCases + ")");
        jdbc.update("DELETE FROM follow_up_checklist_items WHERE follow_up_case_id IN (" + markedCases + ")");
        jdbc.update("DELETE FROM exam_assignments WHERE exam_type = 'ADDITIONAL' "
                + "AND source_follow_up_case_id IN (" + markedCases + ")");
        jdbc.update("DELETE FROM follow_up_drafts WHERE follow_up_case_id IN (" + markedCases + ")");
        String markedSubmissions = "SELECT id FROM (SELECT id FROM exam_submissions WHERE original_filename = '"
                + MARKER_FILE + "') AS marked_submissions";
        jdbc.update("DELETE FROM follow_up_cases WHERE designation_reason = '" + MARKER + "'");
        jdbc.update("DELETE FROM exam_submission_reviews WHERE exam_submission_id IN (" + markedSubmissions + ")");
        jdbc.update("DELETE FROM exam_submission_judgments WHERE exam_submission_id IN (" + markedSubmissions + ")");
        jdbc.update("DELETE FROM exam_submissions WHERE original_filename = '" + MARKER_FILE + "'");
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
    @DisplayName("UT-BE-HEALTH-120 같은 안내 전 건에 안내를 동시에 두 번 보내도 추가검진·체크리스트는 한 번만 만들고 나중 요청은 재안내가 된다")
    void concurrentSendCreatesAdditionalExamOnce() throws Exception {
        String token = login();
        long healthAccountId = jdbc.queryForObject("SELECT id FROM accounts WHERE email = ?", Long.class,
                HEALTH_EMAIL);
        long employeeAccountId = jdbc.queryForObject("SELECT id FROM accounts WHERE email = ?", Long.class,
                EMPLOYEE_EMAIL);
        long assignmentId = jdbc.queryForObject(
                "SELECT id FROM exam_assignments WHERE employee_id = ? AND exam_type = 'REGULAR'", Long.class,
                employeeId);

        // 이 테스트에서만 쓰는 승인된 결과지·안내 전 사후관리 건·검토 완료된 초안을 커밋해 둔다.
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
                + "VALUES (?, ?, ?, ?, ?, 'PENDING', ?)", assignmentId, submissionId, employeeId, healthAccountId,
                healthAccountId, MARKER);
        long caseId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("INSERT INTO follow_up_drafts (follow_up_case_id, ai_summary, generated_body, "
                + "reviewed_by_account_id, reviewed_at) VALUES (?, '요약(가짜)', '안녕하세요 {employeeName}님(가짜)', ?, "
                + "UTC_TIMESTAMP())", caseId, healthAccountId);
        long draftId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);

        String json = "{\"draftId\":" + draftId + ",\"title\":\"동시 발송(가짜)\",\"needsAdditionalExam\":true}";
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        Callable<JsonNode[]> request = () -> {
            ready.countDown();
            assertThat(go.await(10, TimeUnit.SECONDS)).isTrue();
            MvcTestResult result = mvc.post().uri("/api/v1/follow-up-cases/" + caseId + "/guidances")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                    .content(json).exchange();
            JsonNode status = objectMapper.valueToTree(result.getResponse().getStatus());
            return new JsonNode[] {status,
                    objectMapper.readTree(result.getResponse().getContentAsByteArray())};
        };

        ExecutorService executor = Executors.newFixedThreadPool(2);
        List<JsonNode[]> responses = new ArrayList<>();
        try {
            List<Future<JsonNode[]>> futures = List.of(executor.submit(request), executor.submit(request));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            for (Future<JsonNode[]> future : futures) {
                responses.add(future.get(60, TimeUnit.SECONDS));
            }
        } finally {
            executor.shutdownNow();
        }

        // 둘 다 성공(201)이고, 추가검진을 만든 응답은 정확히 하나(먼저 들어온 첫 발송)다. 나머지는 재안내다.
        assertThat(responses).allSatisfy(response -> {
            assertThat(response[0].asInt()).isEqualTo(201);
            assertThat(response[1].path("data").path("deliveryStatus").asString()).isEqualTo("SENT");
            assertThat(response[1].path("data").path("caseStatus").asString()).isEqualTo("IN_PROGRESS");
        });
        long withAdditionalExam = responses.stream().filter(response -> {
            JsonNode additional = response[1].path("data").path("additionalExam");
            return !additional.isMissingNode() && !additional.isNull();
        }).count();
        assertThat(withAdditionalExam).isEqualTo(1);

        assertThat(jdbc.queryForObject("SELECT status FROM follow_up_cases WHERE id = ?", String.class, caseId))
                .isEqualTo("IN_PROGRESS");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM exam_assignments WHERE employee_id = ? "
                + "AND exam_type = 'ADDITIONAL' AND source_follow_up_case_id = ?", Integer.class, employeeId, caseId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM follow_up_checklist_items WHERE follow_up_case_id = ?",
                Integer.class, caseId)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE follow_up_case_id = ?",
                Integer.class, caseId)).isEqualTo(2);
    }
}
