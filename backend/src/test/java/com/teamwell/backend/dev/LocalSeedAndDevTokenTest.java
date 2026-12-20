package com.teamwell.backend.dev;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.JwtTokenProvider;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * local 프로필에서 개발용 시드와 개발용 토큰이 켜지는지 확인한다.
 * 시드는 Flyway가 앱을 띄울 때 넣으므로 MySQL이 필요하다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class LocalSeedAndDevTokenTest {

    private static final String SEED_PASSWORD = "teamwell-local-pass";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @Transactional
    @DisplayName("UT-BE-COMMON-003 local 프로필이면 시드 계정 5개가 역할별로 들어가고 비밀번호가 맞는다")
    void seedAccountsExist() {
        assertSeedAccount("operator@teamwell.test", AccountRole.OPERATOR);
        assertSeedAccount("hr@teamwell.test", AccountRole.COMPANY_ADMIN);
        assertSeedAccount("health@teamwell.test", AccountRole.HEALTH_MANAGER);
        assertSeedAccount("employee1@teamwell.test", AccountRole.EMPLOYEE);
        assertSeedAccount("employee2@teamwell.test", AccountRole.EMPLOYEE);
    }

    @Test
    @DisplayName("UT-BE-COMMON-004 local 프로필이면 시드 임직원 4명에게 올해 정기검진이 지정되어 있다")
    void seedExamAssignmentsExist() {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM exam_assignments AS a
                JOIN employees AS e ON e.id = a.employee_id
                JOIN companies AS c ON c.id = e.company_id
                WHERE c.business_registration_no = '0000000001'
                  AND a.exam_year = ? AND a.exam_type = 'REGULAR'
                """, Integer.class, LocalDate.now().getYear());

        assertThat(count).isEqualTo(4);
    }

    @Test
    @DisplayName("UT-BE-COMMON-005 local 프로필이면 시드 계정 이메일로 그 역할의 개발용 토큰을 받는다")
    void issuesDevToken() {
        Account health = accountRepository.findByEmail("health@teamwell.test").orElseThrow();

        var result = mvc.post().uri("/api/v1/dev/tokens")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "Health@teamwell.test"}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsByteArray());
        assertThat(body.get("accountId").asLong()).isEqualTo(health.getId());
        assertThat(body.get("role").asString()).isEqualTo("HEALTH_MANAGER");
        Claims claims = jwtTokenProvider.parse(body.get("accessToken").asString());
        assertThat(claims.getSubject()).isEqualTo(String.valueOf(health.getId()));
        assertThat(claims.get(JwtTokenProvider.ROLE_CLAIM, String.class)).isEqualTo("HEALTH_MANAGER");
    }

    @Test
    @DisplayName("UT-BE-COMMON-006 없는 이메일이면 404 RESOURCE_NOT_FOUND를 준다")
    void unknownEmailReturnsNotFound() {
        assertThat(mvc.post().uri("/api/v1/dev/tokens")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "nobody@teamwell.test"}
                        """))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"error": {"code": "RESOURCE_NOT_FOUND"}}
                        """);
    }

    private void assertSeedAccount(String email, AccountRole role) {
        Account account = accountRepository.findByEmail(email).orElseThrow();
        assertThat(account.getRole()).isEqualTo(role);
        assertThat(account.getEmailVerifiedAt()).isNotNull();
        assertThat(passwordEncoder.matches(SEED_PASSWORD, account.getPasswordHash())).isTrue();
        if (role == AccountRole.OPERATOR) {
            assertThat(account.getEmployee()).isNull();
        } else {
            assertThat(account.getEmployee().getCompany().getBusinessRegistrationNo()).isEqualTo("0000000001");
        }
    }
}
