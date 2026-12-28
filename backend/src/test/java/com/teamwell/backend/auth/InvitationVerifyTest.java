package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import com.teamwell.backend.ops.InvitationTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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
 * 초대 링크 확인(API-AUTH-008) 테스트. 가짜 기업과 초대를 넣고 링크 상태별 응답을 확인한다.
 * 앱 전체를 띄우고 Flyway 시드를 쓰므로 MySQL이 필요하다. 클래스 전체 @Transactional로 넣은 데이터를 되돌린다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class InvitationVerifyTest {

    private static final String VERIFY_PATH = "/api/v1/auth/invitations/verify";
    private static final String BUSINESS_NO = "0000000099";
    private static final String INVITED_EMAIL = "ut-invite@teamwell.test";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InvitationTokenProvider invitationTokenProvider;

    @Autowired
    private SignupTokenProvider signupTokenProvider;

    private String invitationToken;

    @BeforeEach
    void setUp() {
        invitationToken = invitationTokenProvider.generateToken();
        jdbcTemplate.update("INSERT INTO companies (name, business_registration_no) VALUES ('초대기업(가짜)', ?)",
                BUSINESS_NO);
        jdbcTemplate.update("""
                INSERT INTO employees (company_id, employee_no, name)
                SELECT id, 'UT-INVITE', '테스트초대' FROM companies WHERE business_registration_no = ?
                """, BUSINESS_NO);
        jdbcTemplate.update("""
                INSERT INTO company_invitations (employee_id, invited_by_account_id, email, token_hash, expires_at)
                SELECT e.id, a.id, ?, ?, ? FROM employees e, accounts a
                WHERE e.employee_no = 'UT-INVITE' AND a.email = 'operator@teamwell.test'
                """, INVITED_EMAIL, invitationTokenProvider.hashToken(invitationToken),
                LocalDateTime.now(ZoneOffset.UTC).plusMinutes(30).withNano(0));
    }

    @Test
    @DisplayName("UT-BE-AUTH-098 유효한 초대 링크면 초대 정보, 비어 있는 명부 칸, 가입 증표를 주고 여러 번 확인할 수 있다")
    void verifiesValidInvitation() throws Exception {
        JsonNode data = verify(invitationToken);

        assertThat(data.path("status").asString()).isEqualTo("VALID");
        assertThat(data.path("name").asString()).isEqualTo("테스트초대");
        assertThat(data.path("invitedEmailMasked").asString()).isEqualTo("u***@teamwell.test");
        assertThat(data.path("missingFields").size()).isEqualTo(7);
        assertThat(signupTokenProvider.parse(data.path("signupToken").asString()).invitationId()).isNotNull();
        assertThat(verify(invitationToken).path("status").asString()).isEqualTo("VALID");
    }

    @Test
    @DisplayName("UT-BE-AUTH-099 없는 초대 링크면 INVALID이고 초대 정보를 주지 않는다")
    void unknownInvitationIsInvalid() throws Exception {
        assertUnusable("unknown-token", "INVALID");
    }

    @Test
    @DisplayName("UT-BE-AUTH-100 만료된 초대 링크면 EXPIRED이고 초대 정보를 주지 않는다")
    void expiredInvitationIsExpired() throws Exception {
        jdbcTemplate.update("UPDATE company_invitations SET expires_at = '2020-01-01' WHERE email = ?", INVITED_EMAIL);

        assertUnusable(invitationToken, "EXPIRED");
    }

    @Test
    @DisplayName("UT-BE-AUTH-101 취소된 초대 링크면 REVOKED이고 초대 정보를 주지 않는다")
    void revokedInvitationIsRevoked() throws Exception {
        jdbcTemplate.update("UPDATE company_invitations SET revoked_at = NOW() WHERE email = ?", INVITED_EMAIL);

        assertUnusable(invitationToken, "REVOKED");
    }

    @Test
    @DisplayName("UT-BE-AUTH-102 이미 사용한 초대 링크면 USED이고 초대 정보를 주지 않는다")
    void usedInvitationIsUsed() throws Exception {
        jdbcTemplate.update("UPDATE company_invitations SET used_at = NOW() WHERE email = ?", INVITED_EMAIL);

        assertUnusable(invitationToken, "USED");
    }

    private JsonNode verify(String token) throws Exception {
        MvcTestResult result = mvc.post().uri(VERIFY_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new InvitationVerifyRequest(token)))
                .exchange();
        assertThat(result).hasStatus(HttpStatus.OK);
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private void assertUnusable(String token, String status) throws Exception {
        JsonNode data = verify(token);

        assertThat(data.path("status").asString()).isEqualTo(status);
        assertThat(data.path("name").isNull()).isTrue();
        assertThat(data.path("signupToken").isNull()).isTrue();
    }
}
