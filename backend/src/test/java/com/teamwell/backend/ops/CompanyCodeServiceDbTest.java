package com.teamwell.backend.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.UUID;

import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.company.CompanyRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 기업코드 중복은 DB의 UNIQUE 제약과 드라이버가 돌려주는 값에 달려 있어 실제 MySQL로 확인한다. */
@SpringBootTest
@Transactional  // 테스트가 끝나면 넣은 데이터를 되돌린다.
class CompanyCodeServiceDbTest {

    private static final LocalDateTime COMPLETED_AT = LocalDateTime.of(2026, 12, 28, 3, 0);
    private static final String TAKEN_CODE = "TW-00AA-00AA";
    private static final String NEW_CODE = "TW-00BB-00BB";

    @Autowired
    private CompanyRepository companyRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private CompanyInvitationRepository invitationRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("UT-BE-OPS-045 다른 기업이 쓰는 기업코드가 나오면 새 코드로 다시 시도해 DB에 저장한다")
    void retriesWithNewCodeWhenCodeIsTakenInDb() {
        Long otherCompanyId = insertCompany(TAKEN_CODE);
        Long companyId = insertCompany(null);
        Long accountId = insertRegisteredFirstAdmin(companyId);

        // @MockitoBean을 쓰면 테스트 서버와 DB 연결 묶음이 하나 더 생기므로 생성기만 바꿔 직접 만든다.
        CompanyCodeGenerator codeGenerator = mock(CompanyCodeGenerator.class);
        when(codeGenerator.generate()).thenReturn(TAKEN_CODE, NEW_CODE);
        CompanyCodeService service = new CompanyCodeService(
                companyRepository, accountRepository, invitationRepository, codeGenerator, entityManager);

        CompanyCodeIssueResult result = service.issueCompanyCode(companyId, accountId, COMPLETED_AT);

        assertThat(result.companyCode()).isEqualTo(NEW_CODE);
        assertThat(findCompanyCode(companyId)).isEqualTo(NEW_CODE);
        assertThat(findCompanyCode(otherCompanyId)).isEqualTo(TAKEN_CODE);
        verify(codeGenerator, times(2)).generate();
    }

    private Long insertCompany(String companyCode) {
        String businessNumber = String.valueOf(1_000_000_000L + Math.floorMod(System.nanoTime(), 8_999_999_999L));
        jdbcTemplate.update(
                "INSERT INTO companies (name, business_registration_no, company_code) VALUES ('테스트 기업', ?, ?)",
                businessNumber, companyCode);
        return lastInsertId();
    }

    /** 계정 생성과 초대 사용 처리까지 끝난 최초 담당자를 넣고 계정 ID를 돌려준다. */
    private Long insertRegisteredFirstAdmin(Long companyId) {
        jdbcTemplate.update("INSERT INTO employees (company_id, employee_no, name) VALUES (?, 'TEST001', '테스트 담당자')",
                companyId);
        Long employeeId = lastInsertId();

        jdbcTemplate.update("INSERT INTO accounts (email, password_hash, role) VALUES (?, 'test-only-hash', 'OPERATOR')",
                randomEmail());
        Long operatorId = lastInsertId();

        jdbcTemplate.update("INSERT INTO accounts (employee_id, email, password_hash, role) "
                + "VALUES (?, ?, 'test-only-hash', 'COMPANY_ADMIN')", employeeId, randomEmail());
        Long accountId = lastInsertId();

        jdbcTemplate.update("INSERT INTO company_invitations "
                        + "(employee_id, invited_by_account_id, email, token_hash, delivery_status, sent_at, expires_at, used_at) "
                        + "VALUES (?, ?, 'invited@example.com', UNHEX(SHA2(?, 256)), 'SENT', ?, ?, ?)",
                employeeId, operatorId, UUID.randomUUID().toString(),
                COMPLETED_AT.minusMinutes(10), COMPLETED_AT.plusMinutes(20), COMPLETED_AT);
        return accountId;
    }

    private String findCompanyCode(Long companyId) {
        return jdbcTemplate.queryForObject("SELECT company_code FROM companies WHERE id = ?", String.class, companyId);
    }

    private Long lastInsertId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private static String randomEmail() {
        return "test-" + UUID.randomUUID() + "@example.com";
    }
}
