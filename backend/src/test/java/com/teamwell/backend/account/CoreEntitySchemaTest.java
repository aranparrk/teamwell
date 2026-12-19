package com.teamwell.backend.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.jdbc.core.JdbcTemplate;

import com.teamwell.backend.company.Company;
import com.teamwell.backend.company.CompanyRepository;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.employee.EmployeeRepository;
import com.teamwell.backend.employee.Gender;

/**
 * 핵심 엔티티(companies·employees·accounts·auth_sessions)가 Flyway 스키마와 맞는지 확인한다.
 * ddl-auto=validate로 띄워서 칸 이름·타입이 다르면 컨텍스트가 뜨지 않는다.
 * 각 테스트는 끝나면 롤백된다(@DataJpaTest 기본 동작).
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class CoreEntitySchemaTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CompanyRepository companyRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private AuthSessionRepository authSessionRepository;

    @Test
    @DisplayName("엔티티와 DB 스키마가 일치하고 저장된 행을 엔티티로 읽는다")
    void readsCoreEntities() {
        // 테스트 데이터는 명백한 가짜 값만 쓴다.
        jdbcTemplate.update("INSERT INTO companies (name, business_registration_no, company_code) "
                + "VALUES ('테스트기업', '0000000000', 'TESTCODE01')");
        Long companyId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("INSERT INTO employees (company_id, employee_no, name, phone_number, gender) "
                + "VALUES (?, 'E0001', '홍길동', '010-0000-0000', 'FEMALE')", companyId);
        Long employeeId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("INSERT INTO accounts (employee_id, email, password_hash, role) "
                + "VALUES (?, 'test-user@example.com', 'not-a-real-hash', 'HEALTH_MANAGER')", employeeId);
        Long accountId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("INSERT INTO auth_sessions (account_id, token_hash, expires_at) "
                + "VALUES (?, UNHEX(REPEAT('AB', 32)), NOW() + INTERVAL 1 DAY)", accountId);

        Company company = companyRepository.findByCompanyCode("TESTCODE01").orElseThrow();
        assertThat(company.getId()).isEqualTo(companyId);
        assertThat(company.getCreatedAt()).isNotNull();

        Employee employee = employeeRepository
                .findByCompanyIdAndEmployeeNoAndEndedAtIsNull(companyId, "E0001").orElseThrow();
        assertThat(employee.getGender()).isEqualTo(Gender.FEMALE);
        assertThat(employee.isActive()).isTrue();

        Account account = accountRepository.findByEmail("test-user@example.com").orElseThrow();
        assertThat(account.getRole()).isEqualTo(AccountRole.HEALTH_MANAGER);
        assertThat(account.getEmployee().getId()).isEqualTo(employeeId);

        byte[] tokenHash = new byte[32];
        Arrays.fill(tokenHash, (byte) 0xAB);
        AuthSession session = authSessionRepository.findByTokenHash(tokenHash).orElseThrow();
        assertThat(session.getAccount().getId()).isEqualTo(accountId);
        assertThat(session.getRevokedAt()).isNull();
    }
}
