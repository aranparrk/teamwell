package com.teamwell.backend.followup;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamwell.backend.auth.LoginRequest;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 대시보드·사후관리 API 테스트가 함께 쓰는 바탕. local 시드 계정으로 로그인하고, 테스트용 가짜 데이터를 JDBC로 넣는다.
 * 테스트는 트랜잭션 안에서 돌고 끝나면 되돌린다. 모든 값은 명백한 가짜다(COM-08).
 * 시드: 인사 TEST-0001, 보건 TEST-0002, 임직원 TEST-0003(employee1)·TEST-0004(employee2). 모두 올해 정기검진 대상이다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
public abstract class FollowUpTestBase {

    protected static final String SEED_PASSWORD = "teamwell-local-pass";
    protected static final String HEALTH_EMAIL = "health@teamwell.test";
    protected static final String EMPLOYEE1_EMAIL = "employee1@teamwell.test";
    protected static final String EMPLOYEE2_EMAIL = "employee2@teamwell.test";
    protected static final String HR_EMAIL = "hr@teamwell.test";
    protected static final String OPERATOR_EMAIL = "operator@teamwell.test";

    @Autowired
    protected MockMvcTester mvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected ObjectMapper objectMapper;

    protected String healthToken;
    protected long healthAccountId;
    protected long employee1Id;
    protected long employee2Id;
    protected long healthEmployeeId;
    protected long employee1AccountId;
    protected long employee2AccountId;
    protected long employee1Assignment;
    protected long employee2Assignment;
    protected long healthAssignment;
    protected int year;

    @BeforeEach
    protected void setUpBase() {
        healthToken = login(HEALTH_EMAIL);
        healthAccountId = accountId(HEALTH_EMAIL);
        employee1Id = employeeId(EMPLOYEE1_EMAIL);
        employee2Id = employeeId(EMPLOYEE2_EMAIL);
        healthEmployeeId = employeeId(HEALTH_EMAIL);
        employee1AccountId = accountId(EMPLOYEE1_EMAIL);
        employee2AccountId = accountId(EMPLOYEE2_EMAIL);
        employee1Assignment = regularAssignment(employee1Id);
        employee2Assignment = regularAssignment(employee2Id);
        healthAssignment = regularAssignment(healthEmployeeId);
        year = jdbc.queryForObject("SELECT exam_year FROM exam_assignments WHERE id = ?", Integer.class,
                employee1Assignment);
    }

    // ---- 요청 ----

    protected String login(String email) {
        MvcTestResult result = mvc.post().uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-CSRF-Protection", "1")
                .content(objectMapper.writeValueAsString(new LoginRequest(email, SEED_PASSWORD)))
                .exchange();
        assertThat(result).hasStatus(HttpStatus.OK);
        return objectMapper.readTree(result.getResponse().getContentAsByteArray())
                .path("data").path("accessToken").asString();
    }

    protected MvcTestResult get(String uri) {
        return get(uri, healthToken);
    }

    protected MvcTestResult get(String uri, String token) {
        return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
    }

    protected MvcTestResult post(String uri, String json) {
        return mvc.post().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + healthToken)
                .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    protected JsonNode body(MvcTestResult result) {
        return objectMapper.readTree(result.getResponse().getContentAsByteArray());
    }

    // ---- 계정·검진 대상 ----

    protected long accountId(String email) {
        return jdbc.queryForObject("SELECT id FROM accounts WHERE email = ?", Long.class, email);
    }

    protected long employeeId(String email) {
        return jdbc.queryForObject("SELECT id FROM employees WHERE work_email = ?", Long.class, email);
    }

    protected long regularAssignment(long employeeId) {
        return jdbc.queryForObject(
                "SELECT id FROM exam_assignments WHERE employee_id = ? AND exam_type = 'REGULAR'", Long.class,
                employeeId);
    }

    protected void endEmployee(long employeeId) {
        jdbc.update("UPDATE employees SET ended_at = NOW() WHERE id = ?", employeeId);
    }

    /** 다른 기업과 그 기업 직원의 올해 정기검진 대상 지정을 만들고 지정 ID를 돌려준다. */
    protected long insertOtherCompanyAssignment() {
        jdbc.update("INSERT INTO companies (name, business_registration_no) VALUES ('다른기업(가짜)', '0000000002')");
        long otherCompanyId = lastInsertId();
        jdbc.update("INSERT INTO employees (company_id, employee_no, name, department) "
                + "VALUES (?, 'OTHER-0001', '타사직원(가짜)', '타사팀')", otherCompanyId);
        long otherEmployeeId = lastInsertId();
        jdbc.update("INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no) "
                + "VALUES (?, ?, 'REGULAR', 1)", otherEmployeeId, year);
        return lastInsertId();
    }

    /** 추가검진 지정(이 작업의 조회 확인용). 사후관리 건 없이도 만들 수 있게 source는 비운다. */
    protected long insertAdditionalAssignment(long employeeId, int roundNo, String dueOn, Long sourceCaseId) {
        jdbc.update("INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no, due_on, "
                + "source_follow_up_case_id) VALUES (?, ?, 'ADDITIONAL', ?, ?, ?)",
                employeeId, year, roundNo, dueOn, sourceCaseId);
        return lastInsertId();
    }

    // ---- 결과지 ----

    protected long insertSubmission(long assignmentId, long submitterAccountId, String submittedAt, String extractionStatus,
            String examinedOn) {
        jdbc.update("""
                INSERT INTO exam_submissions (exam_assignment_id, submitted_by_account_id, pdf_storage_key,
                    original_filename, file_size_bytes, examined_on, extraction_status, overall_finding, submitted_at)
                VALUES (?, ?, 'sample.pdf', '결과지(가짜).pdf', 1000, ?, ?, '예시 소견', ?)
                """, assignmentId, submitterAccountId, examinedOn, extractionStatus, submittedAt);
        return lastInsertId();
    }

    protected void insertJudgment(long submissionId, String judgmentCode) {
        jdbc.update("INSERT INTO exam_submission_judgments (exam_submission_id, judgment_code) VALUES (?, ?)",
                submissionId, judgmentCode);
    }

    protected void insertResultItem(long submissionId) {
        jdbc.update("""
                INSERT INTO exam_result_items (exam_submission_id, item_code, item_name, numeric_value, unit,
                    reference_range)
                VALUES (?, 'FBS', '공복혈당', 110, 'mg/dL', '70~99')
                """, submissionId);
    }

    protected void insertReview(long submissionId, String action) {
        jdbc.update("INSERT INTO exam_submission_reviews (exam_submission_id, reviewer_account_id, action, reason) "
                + "VALUES (?, ?, ?, ?)", submissionId, healthAccountId, action,
                "APPROVED".equals(action) ? null : "사유(가짜)");
    }

    /** 승인된 결과지 한 장(추출 성공, 검진일 있음, 판정 있음). */
    protected long insertApprovedSubmission(long assignmentId, long submitterAccountId, String submittedAt,
            String... judgments) {
        long submission = insertSubmission(assignmentId, submitterAccountId, submittedAt, "SUCCEEDED", "2026-11-20");
        for (String judgment : judgments) {
            insertJudgment(submission, judgment);
        }
        insertReview(submission, "APPROVED");
        return submission;
    }

    // ---- 사후관리 ----

    protected long insertCase(long assignmentId, long submissionId, long employeeId, String status) {
        // 완료·취소는 DB 검사(CHECK)가 함께 채워진 값만 받으므로 처음부터 같이 넣는다.
        String extraColumns = switch (status) {
            case "COMPLETED" -> ", completed_at, closure_reason";
            case "CANCELED" -> ", canceled_at, canceled_by_account_id";
            default -> "";
        };
        String extraValues = switch (status) {
            case "COMPLETED" -> ", NOW(), 'CONFIRMED'";
            case "CANCELED" -> ", NOW(), " + healthAccountId;
            default -> "";
        };
        jdbc.update("INSERT INTO follow_up_cases (exam_assignment_id, exam_submission_id, employee_id, "
                + "designated_by_account_id, assigned_to_account_id, status, designation_reason" + extraColumns + ") "
                + "VALUES (?, ?, ?, ?, ?, ?, '지정 사유(가짜)'" + extraValues + ")",
                assignmentId, submissionId, employeeId, healthAccountId, healthAccountId, status);
        return lastInsertId();
    }

    /** 승인된 결과지와 그것을 근거로 한 사후관리 건을 만든다. 판정을 안 주면 일반질환 의심이다. */
    protected long insertApprovedCase(long assignmentId, long employeeId, long accountId, String status,
            String... judgments) {
        long submission = insertApprovedSubmission(assignmentId, accountId, "2026-12-01 01:00:00",
                judgments.length == 0 ? new String[] {"GENERAL_DISEASE_SUSPECTED"} : judgments);
        return insertCase(assignmentId, submission, employeeId, status);
    }

    /** 같은 기업의 보건 담당자 계정을 하나 더 만들고 계정 ID를 돌려준다. */
    protected long insertSecondHealthManager(long companyId, String email) {
        jdbc.update("INSERT INTO employees (company_id, employee_no, name, department) "
                + "VALUES (?, 'TEST-0090', '두번째보건(가짜)', '보건팀')", companyId);
        jdbc.update("INSERT INTO accounts (employee_id, email, email_verified_at, password_hash, role) "
                + "VALUES (?, ?, NOW(), '{noop}fake', 'HEALTH_MANAGER')", lastInsertId(), email);
        return lastInsertId();
    }

    protected long companyId() {
        return jdbc.queryForObject("SELECT company_id FROM employees WHERE id = ?", Long.class, healthEmployeeId);
    }

    protected long insertDraft(long caseId) {
        jdbc.update("INSERT INTO follow_up_drafts (follow_up_case_id, generated_body) VALUES (?, '초안 본문(가짜)')",
                caseId);
        return lastInsertId();
    }

    /**
     * 사후관리 안내 알림 한 건. sentDaysAgo가 null이면 발송 성공 기록이 없다. 아니면 그만큼 전에 발송에 성공했다.
     *
     * @param read 직원이 열었으면 true
     */
    protected long insertGuidance(long caseId, Long draftId, Integer sentDaysAgo, boolean read) {
        jdbc.update("INSERT INTO notifications (follow_up_case_id, follow_up_draft_id, created_by_account_id, "
                + "notification_type, title, body, read_at) "
                + "VALUES (?, ?, ?, 'FOLLOW_UP_GUIDANCE', '안내(가짜)', '본문(가짜)', " + (read ? "NOW()" : "NULL") + ")",
                caseId, draftId, healthAccountId);
        long notificationId = lastInsertId();
        if (sentDaysAgo != null) {
            jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status, attempted_at) "
                    + "VALUES (?, 'SENT', UTC_TIMESTAMP() - INTERVAL ? DAY)", notificationId, sentDaysAgo);
        }
        return notificationId;
    }

    protected int accessLogCount(String accessType) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM health_data_access_logs WHERE access_type = ?",
                Integer.class, accessType);
    }

    protected int totalAccessLogCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM health_data_access_logs", Integer.class);
    }

    protected long lastInsertId() {
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
