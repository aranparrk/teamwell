package com.teamwell.backend.employee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthService;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.LoginRequest;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;

/** MySQL에서 퇴사 처리의 전체 롤백과 사번 재사용 제약을 확인한다. */
@SpringBootTest
class EmployeeOffboardingIntegrationTest {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Seoul");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EmployeeOffboardingService service;

    @Autowired
    private AuthService authService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoSpyBean
    private EmployeeAffiliationHistoryRepository affiliationHistoryRepository;

    private Long companyId;
    private Long actorEmployeeId;
    private Long targetEmployeeId;
    private Long actorAccountId;
    private Long targetAccountId;
    private String targetEmployeeNo;
    private String targetEmail;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String businessNo = suffix.substring(0, 10);
        jdbcTemplate.update("INSERT INTO companies (name, business_registration_no) VALUES ('퇴사 테스트 기업', ?)",
                businessNo);
        companyId = lastInsertId();
        targetEmployeeNo = "E" + suffix.substring(10, 17);
        String testPassword = "test-password-not-for-use";

        jdbcTemplate.update("INSERT INTO employees (company_id, employee_no, name) VALUES (?, 'ADMIN', '관리자')",
                companyId);
        actorEmployeeId = lastInsertId();
        jdbcTemplate.update("INSERT INTO accounts (employee_id, email, password_hash, role) "
                + "VALUES (?, ?, ?, 'COMPANY_ADMIN')", actorEmployeeId, email(suffix, "admin"),
                passwordEncoder.encode(testPassword));
        actorAccountId = lastInsertId();

        jdbcTemplate.update("INSERT INTO employees (company_id, employee_no, name) VALUES (?, ?, '퇴사 대상')",
                companyId, targetEmployeeNo);
        targetEmployeeId = lastInsertId();
        jdbcTemplate.update("INSERT INTO accounts (employee_id, email, password_hash, role) "
                + "VALUES (?, ?, ?, 'EMPLOYEE')", targetEmployeeId, email(suffix, "employee"),
                passwordEncoder.encode(testPassword));
        targetEmail = email(suffix, "employee");
        targetAccountId = lastInsertId();
        jdbcTemplate.update("INSERT INTO auth_sessions (account_id, token_hash, expires_at) "
                + "VALUES (?, UNHEX(SHA2(?, 256)), NOW() + INTERVAL 1 DAY)", targetAccountId, suffix);
    }

    @AfterEach
    void tearDown() {
        if (companyId == null) return;
        jdbcTemplate.update("DELETE FROM auth_sessions WHERE account_id IN (?, ?)", actorAccountId, targetAccountId);
        jdbcTemplate.update("DELETE FROM employee_affiliation_history WHERE employee_id IN (?, ?)",
                actorEmployeeId, targetEmployeeId);
        jdbcTemplate.update("DELETE FROM follow_up_cases WHERE employee_id = ?", targetEmployeeId);
        jdbcTemplate.update("DELETE FROM exam_submissions WHERE exam_assignment_id IN "
                + "(SELECT id FROM exam_assignments WHERE employee_id = ?)", targetEmployeeId);
        jdbcTemplate.update("DELETE FROM exam_assignments WHERE employee_id = ?", targetEmployeeId);
        jdbcTemplate.update("DELETE FROM accounts WHERE id IN (?, ?)", actorAccountId, targetAccountId);
        jdbcTemplate.update("DELETE FROM employees WHERE company_id = ?", companyId);
        jdbcTemplate.update("DELETE FROM companies WHERE id = ?", companyId);
        reset(affiliationHistoryRepository);
    }

    @Test
    @DisplayName("UT-BE-CORP-083 중간 이력 저장이 실패하면 퇴사 처리의 모든 DB 변경을 롤백한다")
    void rollsBackEveryStepWhenAffiliationHistoryCannotBeInserted() {
        doThrow(new DataIntegrityViolationException("forced test failure"))
                .when(affiliationHistoryRepository).saveAndFlush(any(EmployeeAffiliationHistory.class));

        assertThatThrownBy(() -> service.resign(principal(), targetEmployeeId,
                new EmployeeOffboardingRequest(LocalDate.now(BUSINESS_ZONE))))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(jdbcTemplate.queryForObject("SELECT ended_at FROM employees WHERE id = ?", Object.class,
                targetEmployeeId)).isNull();
        assertThat(jdbcTemplate.queryForObject("SELECT employee_id FROM accounts WHERE id = ?", Long.class,
                targetAccountId)).isEqualTo(targetEmployeeId);
        assertThat(jdbcTemplate.queryForObject("SELECT role FROM accounts WHERE id = ?", String.class,
                targetAccountId)).isEqualTo(AccountRole.EMPLOYEE.name());
        assertThat(jdbcTemplate.queryForObject("SELECT revoked_at FROM auth_sessions WHERE account_id = ?",
                Object.class, targetAccountId)).isNull();
    }

    @Test
    @DisplayName("UT-BE-CORP-084 퇴사한 사번은 재사용할 수 있고 이전 계정과 세션은 분리된다")
    void releasesEmployeeNumberAndDetachesThePersonalAccount() {
        LocalDate offboardingDate = LocalDate.now(BUSINESS_ZONE);
        addFollowUpCase("PENDING", (short) 2024);
        addFollowUpCase("IN_PROGRESS", (short) 2025);

        EmployeeOffboardingResponse response = service.resign(principal(), targetEmployeeId,
                new EmployeeOffboardingRequest(offboardingDate));

        assertThat(response.offboardingDate()).isEqualTo(offboardingDate);
        assertThat(response.accountId()).isEqualTo(targetAccountId);
        assertThat(response.accountRole()).isEqualTo(AccountRole.EMPLOYEE);
        assertThat(response.closedFollowUpCaseCount()).isEqualTo(2);
        assertThat(response.endedAt().toString()).endsWith("Z");
        assertThat(jdbcTemplate.queryForObject("SELECT ended_at FROM employees WHERE id = ?", Object.class,
                targetEmployeeId)).isNotNull();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM employee_affiliation_history "
                + "WHERE employee_id = ? AND account_id = ?", Integer.class, targetEmployeeId, targetAccountId))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT employee_id FROM accounts WHERE id = ?", Object.class,
                targetAccountId)).isNull();
        assertThat(jdbcTemplate.queryForObject("SELECT role FROM accounts WHERE id = ?", String.class,
                targetAccountId)).isEqualTo(AccountRole.EMPLOYEE.name());
        assertThat(jdbcTemplate.queryForObject("SELECT revoked_at FROM auth_sessions WHERE account_id = ?",
                Object.class, targetAccountId)).isNotNull();

        jdbcTemplate.update("INSERT INTO employees (company_id, employee_no, name) VALUES (?, ?, '재사용 사번')",
                companyId, targetEmployeeNo);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM employees "
                + "WHERE company_id = ? AND employee_no = ? AND ended_at IS NULL", Integer.class,
                companyId, targetEmployeeNo)).isEqualTo(1);
        assertThatThrownBy(() -> authService.login(new LoginRequest(targetEmail, "test-password-not-for-use")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.FORBIDDEN);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM follow_up_cases "
                + "WHERE employee_id = ? AND status = 'COMPLETED' AND closure_reason = 'RESIGNED' "
                + "AND completed_at IS NOT NULL", Integer.class, targetEmployeeId)).isEqualTo(2);
    }

    private AuthenticatedAccount principal() {
        return new AuthenticatedAccount(actorAccountId, 1L, AccountRole.COMPANY_ADMIN);
    }

    private Long lastInsertId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void addFollowUpCase(String status, short examYear) {
        jdbcTemplate.update("INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no) "
                + "VALUES (?, ?, 'REGULAR', 1)", targetEmployeeId, examYear);
        Long assignmentId = lastInsertId();
        jdbcTemplate.update("INSERT INTO exam_submissions "
                + "(exam_assignment_id, submitted_by_account_id, pdf_storage_key, original_filename, file_size_bytes) "
                + "VALUES (?, ?, ?, 'test.pdf', 100)", assignmentId, targetAccountId,
                "test/offboarding-" + assignmentId + ".pdf");
        Long submissionId = lastInsertId();
        jdbcTemplate.update("INSERT INTO follow_up_cases "
                + "(exam_assignment_id, exam_submission_id, employee_id, designated_by_account_id, status) "
                + "VALUES (?, ?, ?, ?, ?)", assignmentId, submissionId, targetEmployeeId, targetAccountId, status);
    }

    private String email(String suffix, String role) {
        return suffix.substring(0, 10) + "." + role + "@teamwell.test";
    }
}
