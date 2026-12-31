package com.teamwell.backend.examsubmission;

import static org.assertj.core.api.Assertions.assertThat;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import com.teamwell.backend.auth.LoginRequest;
import tools.jackson.databind.ObjectMapper;

/**
 * 검진 결과 API 테스트가 함께 쓰는 도우미. local 시드 계정으로 로그인하고, 테스트용 가짜 데이터를 JDBC로 넣는다.
 * 모든 값은 명백한 가짜다(COM-08).
 */
final class ExamSubmissionTestSupport {

    static final String SEED_PASSWORD = "teamwell-local-pass";
    static final String HEALTH_EMAIL = "health@teamwell.test";
    static final String EMPLOYEE_EMAIL = "employee1@teamwell.test";
    static final String HR_EMAIL = "hr@teamwell.test";

    private final MockMvcTester mvc;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    ExamSubmissionTestSupport(MockMvcTester mvc, JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.mvc = mvc;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    /** 시드 계정으로 로그인해 Access Token을 받는다. */
    String login(String email) {
        MvcTestResult result = mvc.post().uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-CSRF-Protection", "1")
                .content(objectMapper.writeValueAsString(new LoginRequest(email, SEED_PASSWORD)))
                .exchange();
        assertThat(result).hasStatus(HttpStatus.OK);
        return objectMapper.readTree(result.getResponse().getContentAsByteArray())
                .path("data").path("accessToken").asString();
    }

    long companyId() {
        return jdbc.queryForObject(
                "SELECT id FROM companies WHERE business_registration_no = '0000000001'", Long.class);
    }

    long employeeIdByEmail(String email) {
        return jdbc.queryForObject("SELECT id FROM employees WHERE work_email = ?", Long.class, email);
    }

    long accountIdByEmail(String email) {
        return jdbc.queryForObject("SELECT id FROM accounts WHERE email = ?", Long.class, email);
    }

    /** 시드 기업에 보건 담당자를 한 명 더 만든다. 본인 건 처리가 막히는 상황을 만들 때 쓴다. */
    void insertSecondHealthManager() {
        jdbc.update("INSERT INTO employees (company_id, employee_no, name, department) "
                + "VALUES (?, 'TEST-0090', '두번째보건(가짜)', '보건팀')", companyId());
        jdbc.update("INSERT INTO accounts (employee_id, email, email_verified_at, password_hash, role) "
                + "VALUES (?, 'second-health@teamwell.test', NOW(), '{noop}fake', 'HEALTH_MANAGER')", lastInsertId());
    }

    /** 시드가 만든 올해 정기검진 대상 지정의 ID. */
    long regularAssignmentId(long employeeId) {
        return jdbc.queryForObject(
                "SELECT id FROM exam_assignments WHERE employee_id = ? AND exam_type = 'REGULAR'",
                Long.class, employeeId);
    }

    int examYear(long assignmentId) {
        return jdbc.queryForObject("SELECT exam_year FROM exam_assignments WHERE id = ?", Integer.class,
                assignmentId);
    }

    /** 다른 기업과 그 기업 직원의 검진 대상 지정을 만들고 지정 ID를 돌려준다. */
    long insertOtherCompanyAssignment(int examYear) {
        jdbc.update("INSERT INTO companies (name, business_registration_no) VALUES ('다른기업(가짜)', '0000000002')");
        long otherCompanyId = lastInsertId();
        jdbc.update("INSERT INTO employees (company_id, employee_no, name, department) "
                + "VALUES (?, 'OTHER-0001', '타사직원(가짜)', '타사팀')", otherCompanyId);
        long otherEmployeeId = lastInsertId();
        jdbc.update("INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no) "
                + "VALUES (?, ?, 'REGULAR', 1)", otherEmployeeId, examYear);
        return lastInsertId();
    }

    /**
     * 결과지 한 장을 넣는다.
     *
     * @param submittedAt 제출 시각 문자열(예: "2026-12-17 05:00:00"). 최신 판단을 정하려고 직접 적는다.
     * @param examinedOn  검진일 문자열. 못 읽은 경우 null
     */
    long insertSubmission(long assignmentId, long submitterAccountId, String submittedAt,
            String extractionStatus, String examinedOn, String pdfKey) {
        jdbc.update("""
                INSERT INTO exam_submissions (exam_assignment_id, submitted_by_account_id, pdf_storage_key,
                    original_filename, file_size_bytes, examined_on, extraction_status, overall_finding, submitted_at)
                VALUES (?, ?, ?, '결과지(가짜).pdf', 1000, ?, ?, '예시 소견', ?)
                """, assignmentId, submitterAccountId, pdfKey, examinedOn, extractionStatus, submittedAt);
        return lastInsertId();
    }

    void insertJudgment(long submissionId, String judgmentCode) {
        jdbc.update("INSERT INTO exam_submission_judgments (exam_submission_id, judgment_code) VALUES (?, ?)",
                submissionId, judgmentCode);
    }

    void insertResultItem(long submissionId) {
        jdbc.update("""
                INSERT INTO exam_result_items (exam_submission_id, item_code, item_name, numeric_value, unit,
                    reference_range)
                VALUES (?, 'FBS', '공복혈당', 110, 'mg/dL', '70~99')
                """, submissionId);
    }

    void insertReview(long submissionId, long reviewerAccountId, String action, String reason) {
        jdbc.update("INSERT INTO exam_submission_reviews (exam_submission_id, reviewer_account_id, action, reason) "
                + "VALUES (?, ?, ?, ?)", submissionId, reviewerAccountId, action, reason);
    }

    int accessLogCount(long submissionId, String accessType) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM health_data_access_logs WHERE exam_submission_id = ? AND access_type = ?",
                Integer.class, submissionId, accessType);
    }

    int totalAccessLogCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM health_data_access_logs", Integer.class);
    }

    private long lastInsertId() {
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
