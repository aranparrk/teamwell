package com.teamwell.backend.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.teamwell.backend.auth.AuthenticatedAccount;

/** MySQL에서 동시 인사 담당자 이관이 한 번만 성공하는지 확인한다. */
@SpringBootTest
class AccountAdminTransferConcurrencyTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AccountRoleService accountRoleService;

    private Long companyId;
    private Long adminEmployeeId;
    private Long adminAccountId;
    private Long firstSuccessorEmployeeId;
    private Long firstSuccessorAccountId;
    private Long secondSuccessorEmployeeId;
    private Long secondSuccessorAccountId;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        jdbcTemplate.update("INSERT INTO companies (name, business_registration_no) VALUES ('이관 동시성 테스트', ?)",
                suffix.substring(0, 10));
        companyId = lastInsertId();

        adminEmployeeId = insertEmployee("ADMIN", "관리자", companyId);
        adminAccountId = insertAccount(adminEmployeeId, email(suffix, "admin"), AccountRole.COMPANY_ADMIN);
        firstSuccessorEmployeeId = insertEmployee("EMP001", "후임1", companyId);
        firstSuccessorAccountId = insertAccount(firstSuccessorEmployeeId, email(suffix, "employee1"), AccountRole.EMPLOYEE);
        secondSuccessorEmployeeId = insertEmployee("EMP002", "후임2", companyId);
        secondSuccessorAccountId = insertAccount(secondSuccessorEmployeeId, email(suffix, "employee2"), AccountRole.EMPLOYEE);

        insertSession(adminAccountId, suffix + "admin");
        insertSession(firstSuccessorAccountId, suffix + "employee1");
        insertSession(secondSuccessorAccountId, suffix + "employee2");
    }

    @AfterEach
    void tearDown() {
        if (companyId == null) return;
        jdbcTemplate.update("DELETE FROM auth_sessions WHERE account_id IN (?, ?, ?)",
                adminAccountId, firstSuccessorAccountId, secondSuccessorAccountId);
        jdbcTemplate.update("DELETE FROM accounts WHERE id IN (?, ?, ?)",
                adminAccountId, firstSuccessorAccountId, secondSuccessorAccountId);
        jdbcTemplate.update("DELETE FROM employees WHERE company_id = ?", companyId);
        jdbcTemplate.update("DELETE FROM companies WHERE id = ?", companyId);
    }

    @Test
    @DisplayName("UT-BE-CORP-094 동시에 권한을 이관해도 한 요청만 성공하고 인사 담당자는 한 명이다")
    void concurrentTransfersAllowOnlyOneSuccessor() throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AuthenticatedAccount principal = new AuthenticatedAccount(adminAccountId, 1L, AccountRole.COMPANY_ADMIN);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Boolean> first = executor.submit(() -> transfer(principal, firstSuccessorAccountId, ready, start));
            Future<Boolean> second = executor.submit(() -> transfer(principal, secondSuccessorAccountId, ready, start));
            ready.await();
            start.countDown();

            int successCount = (first.get() ? 1 : 0) + (second.get() ? 1 : 0);
            assertThat(successCount).isEqualTo(1);
        }

        assertThat(jdbcTemplate.queryForObject("SELECT role FROM accounts WHERE id = ?", String.class,
                adminAccountId)).isEqualTo(AccountRole.EMPLOYEE.name());
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM accounts a JOIN employees e "
                + "ON e.id = a.employee_id WHERE e.company_id = ? AND e.ended_at IS NULL "
                + "AND a.role = 'COMPANY_ADMIN' AND a.disabled_at IS NULL", Integer.class, companyId)).isEqualTo(1);
    }

    private boolean transfer(AuthenticatedAccount principal, Long successorId,
            CountDownLatch ready, CountDownLatch start) throws InterruptedException {
        ready.countDown();
        start.await();
        try {
            accountRoleService.transferCompanyAdmin(principal, successorId);
            return true;
        } catch (com.teamwell.backend.global.error.BusinessException exception) {
            return false;
        }
    }

    private Long insertEmployee(String employeeNo, String name, Long companyId) {
        jdbcTemplate.update("INSERT INTO employees (company_id, employee_no, name) VALUES (?, ?, ?)",
                companyId, employeeNo, name);
        return lastInsertId();
    }

    private Long insertAccount(Long employeeId, String email, AccountRole role) {
        jdbcTemplate.update("INSERT INTO accounts (employee_id, email, password_hash, role) "
                + "VALUES (?, ?, 'test-only-password-hash', ?)", employeeId, email, role.name());
        return lastInsertId();
    }

    private void insertSession(Long accountId, String tokenSeed) {
        jdbcTemplate.update("INSERT INTO auth_sessions (account_id, token_hash, expires_at) "
                + "VALUES (?, UNHEX(SHA2(?, 256)), NOW() + INTERVAL 1 DAY)", accountId, tokenSeed);
    }

    private Long lastInsertId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private String email(String suffix, String role) {
        return suffix.substring(0, 8) + "." + role + "@teamwell.test";
    }
}
