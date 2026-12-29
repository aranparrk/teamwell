package com.teamwell.backend.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.TermCatalog;
import com.teamwell.backend.global.message.MailSender;
import com.teamwell.backend.support.WithAuthenticatedAccount;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.ObjectMapper;

/** 기업 상세 조회·정보 수정(API-OPS-008, 009) 테스트. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional  // 테스트가 끝나면 넣은 데이터를 되돌린다.
@WithAuthenticatedAccount(role = AccountRole.OPERATOR)
class OpsCompanyDetailTest {

    private static final String URL = "/api/v1/ops/companies/{companyId}";
    private static final String OLD_EMAIL = "old@example.com";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TermCatalog termCatalog;

    // 메일을 실제로 보내지 않고, 보내려 했는지만 확인한다.
    @MockitoBean
    private MailSender mailSender;

    private Long operatorId;
    private Long companyId;
    private Long employeeId;
    private String invitationToken;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("INSERT INTO accounts (email, password_hash, role) VALUES (?, 'test-only-hash', 'OPERATOR')",
                randomEmail());
        operatorId = lastInsertId();
        // 초대 행에 운영자 계정이 연결되므로 DB에 실제로 있는 계정으로 로그인한다.
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new AuthenticatedAccount(operatorId, 1L, AccountRole.OPERATOR), null,
                List.of(new SimpleGrantedAuthority("ROLE_OPERATOR"))));

        companyId = insertCompany();
        jdbcTemplate.update("INSERT INTO employees (company_id, employee_no, name) VALUES (?, 'TEST001', '테스트 담당자')",
                companyId);
        employeeId = lastInsertId();
        invitationToken = UUID.randomUUID().toString();
        jdbcTemplate.update("INSERT INTO company_invitations "
                        + "(employee_id, invited_by_account_id, email, token_hash, delivery_status, sent_at, expires_at) "
                        + "VALUES (?, ?, ?, UNHEX(SHA2(?, 256)), 'SENT', ?, ?)",
                employeeId, operatorId, OLD_EMAIL, invitationToken, utcNow(), utcNow().plusMinutes(20));
    }

    @Test
    @DisplayName("UT-BE-OPS-068 가입 전 기업 상세는 담당자 정보와 초대 상태를 주고 기업코드는 null이다")
    void returnsDetailBeforeSignup() throws Exception {
        mvc.perform(get(URL, companyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.companyName").value("테스트 기업"))
                .andExpect(jsonPath("$.data.companyCode").value(nullValue()))
                .andExpect(jsonPath("$.data.firstAdmin.name").value("테스트 담당자"))
                .andExpect(jsonPath("$.data.firstAdmin.email").value(OLD_EMAIL))
                .andExpect(jsonPath("$.data.firstAdmin.employeeNo").value("TEST001"))
                .andExpect(jsonPath("$.data.invitationStatus").value("SENT"))
                .andExpect(jsonPath("$.data.signupStatus").value("PENDING"));
    }

    @Test
    @DisplayName("UT-BE-OPS-069 가입 완료 기업 상세는 기업코드를 주고 invitationStatus는 null이다")
    void returnsDetailAfterSignup() throws Exception {
        String code = completeSignup();

        mvc.perform(get(URL, companyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.companyCode").value(code))
                .andExpect(jsonPath("$.data.invitationStatus").value(nullValue()))
                .andExpect(jsonPath("$.data.signupStatus").value("COMPLETED"));
    }

    @Test
    @DisplayName("UT-BE-OPS-070 없는 기업을 조회하거나 수정하면 404를 준다")
    void returnsNotFound() throws Exception {
        mvc.perform(get(URL, 0))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
        update(0L, "{\"companyName\": \"새 기업명\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    @DisplayName("UT-BE-OPS-071 가입 전에는 보낸 항목만 바꾸고 초대 상태는 유지한다")
    void updatesOnlyGivenFields() throws Exception {
        String newNumber = randomBusinessNumber();

        update(companyId, "{\"businessNumber\": \"%s\", \"firstAdminName\": \" 새 담당자 \"}".formatted(newNumber))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.companyName").value("테스트 기업"))
                .andExpect(jsonPath("$.data.firstAdminEmail").value(OLD_EMAIL))
                .andExpect(jsonPath("$.data.invitationStatus").value("SENT"));

        mvc.perform(get(URL, companyId))
                .andExpect(jsonPath("$.data.businessNumber").value(newNumber))
                .andExpect(jsonPath("$.data.firstAdmin.name").value("새 담당자"))
                .andExpect(jsonPath("$.data.firstAdmin.employeeNo").value("TEST001"));
    }

    @Test
    @DisplayName("UT-BE-OPS-056 가입 전 초대 이메일을 바꾸면 기존 링크를 폐기하고 초대 상태를 미발송으로 바꾼다")
    void revokesInvitationWhenEmailChanges() throws Exception {
        update(companyId, "{\"firstAdminEmail\": \"New@example.com\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.firstAdminEmail").value("new@example.com"))
                .andExpect(jsonPath("$.data.invitationStatus").value("NOT_SENT"));

        assertThat(countUsableInvitations()).isZero();
        // 이전 주소로 보낸 기록은 그대로 남는다.
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM company_invitations "
                + "WHERE employee_id = ? AND email = ? AND delivery_status = 'SENT'",
                Integer.class, employeeId, OLD_EMAIL)).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-OPS-057 초대 이메일을 바꿔도 메일이 저절로 나가지 않는다")
    void doesNotSendMailWhenEmailChanges() throws Exception {
        update(companyId, "{\"firstAdminEmail\": \"new@example.com\"}").andExpect(status().isOk());

        verifyNoInteractions(mailSender);
    }

    @Test
    @DisplayName("UT-BE-OPS-058 이메일을 바꾸기 전의 초대 링크로는 가입할 수 없다")
    void rejectsSignupWithPreviousLink() throws Exception {
        // 담당자가 링크를 열어 둔 사이에 운영자가 이메일을 바꾼 상황이다.
        String verified = mvc.perform(post("/api/v1/auth/invitations/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("invitationToken", invitationToken))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String signupToken = objectMapper.readTree(verified).path("data").path("signupToken").asString();
        assertThat(signupToken).isNotBlank();
        update(companyId, "{\"firstAdminEmail\": \"new@example.com\"}").andExpect(status().isOk());

        List<Map<String, String>> consents = termCatalog.getTerms().stream()
                .map(term -> Map.of("termCode", term.code(), "termVersion", term.version()))
                .toList();
        mvc.perform(post("/api/v1/auth/registrations")
                        .header("X-CSRF-Protection", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "signupToken", signupToken, "email", randomEmail(),
                                "password", "fake-password-only-for-test",
                                "passwordConfirmation", "fake-password-only-for-test",
                                "consents", consents))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("AUTH_REQUIRED"));

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM accounts WHERE employee_id = ?",
                Integer.class, employeeId)).isZero();
    }

    @Test
    @DisplayName("UT-BE-OPS-072 같은 초대 이메일을 보내면 링크를 취소하지 않는다")
    void keepsInvitationWhenEmailIsSame() throws Exception {
        update(companyId, "{\"firstAdminEmail\": \"OLD@example.com\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.invitationStatus").value("SENT"));

        assertThat(countUsableInvitations()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-OPS-050 가입 후 사업자번호·최초 담당자 정보 수정은 막는다")
    void rejectsRestrictedFieldsAfterSignup() throws Exception {
        completeSignup();

        for (String body : List.of(
                "{\"businessNumber\": \"%s\"}".formatted(randomBusinessNumber()),
                "{\"firstAdminName\": \"새 담당자\"}",
                "{\"firstAdminEmail\": \"new@example.com\"}",
                "{\"firstAdminEmployeeNo\": \"TEST002\"}",
                "{\"companyName\": \"새 기업명\", \"firstAdminName\": \"새 담당자\"}")) {
            update(companyId, body)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error.code").value("INVALID_STATE"));
        }
        mvc.perform(get(URL, companyId)).andExpect(jsonPath("$.data.companyName").value("테스트 기업"));
    }

    @Test
    @DisplayName("UT-BE-OPS-073 가입 후에도 기업명은 수정할 수 있고 기업코드는 유지한다")
    void updatesCompanyNameAfterSignup() throws Exception {
        String code = completeSignup();

        update(companyId, "{\"companyName\": \"새 기업명\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.companyName").value("새 기업명"))
                .andExpect(jsonPath("$.data.signupStatus").value("COMPLETED"));

        mvc.perform(get(URL, companyId)).andExpect(jsonPath("$.data.companyCode").value(code));
    }

    @Test
    @DisplayName("UT-BE-OPS-074 다른 기업의 사업자등록번호로 바꾸면 409를 주고 자기 번호는 허용한다")
    void rejectsDuplicateBusinessNumber() throws Exception {
        update(companyId, "{\"businessNumber\": \"%s\"}".formatted(findBusinessNumber(companyId)))
                .andExpect(status().isOk());

        update(companyId, "{\"businessNumber\": \"%s\"}".formatted(findBusinessNumber(insertCompany())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_RESOURCE"))
                .andExpect(jsonPath("$.error.message").value("이미 등록된 사업자등록번호입니다."));
    }

    @Test
    @DisplayName("UT-BE-OPS-075 수정값이 없거나 형식이 틀리면 400을 준다")
    void rejectsInvalidRequest() throws Exception {
        for (String body : List.of("{}", "{\"companyName\": \" \"}", "{\"companyName\": null}",
                "{\"businessNumber\": \"123\"}", "{\"firstAdminEmail\": \"example\"}", "{\"firstAdminEmail\": \"\"}")) {
            update(companyId, body)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        }
    }

    private ResultActions update(Long id, String body) throws Exception {
        return mvc.perform(patch(URL, id).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    /** 최초 담당자의 계정 생성과 기업코드 발급이 끝난 상태로 만들고 기업코드를 돌려준다. */
    private String completeSignup() {
        String code = "TW-" + UUID.randomUUID().toString().substring(0, 8);
        jdbcTemplate.update("INSERT INTO accounts (employee_id, email, password_hash, role) "
                + "VALUES (?, ?, 'test-only-hash', 'COMPANY_ADMIN')", employeeId, randomEmail());
        jdbcTemplate.update("UPDATE company_invitations SET used_at = ? WHERE employee_id = ?", utcNow(), employeeId);
        jdbcTemplate.update("UPDATE companies SET company_code = ? WHERE id = ?", code, companyId);
        return code;
    }

    private Long insertCompany() {
        jdbcTemplate.update("INSERT INTO companies (name, business_registration_no) VALUES ('테스트 기업', ?)",
                randomBusinessNumber());
        return lastInsertId();
    }

    private String findBusinessNumber(Long id) {
        return jdbcTemplate.queryForObject(
                "SELECT business_registration_no FROM companies WHERE id = ?", String.class, id);
    }

    private int countUsableInvitations() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM company_invitations "
                + "WHERE employee_id = ? AND used_at IS NULL AND revoked_at IS NULL", Integer.class, employeeId);
    }

    private Long lastInsertId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private static LocalDateTime utcNow() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    private static String randomBusinessNumber() {
        return String.valueOf(1_000_000_000L + Math.floorMod(System.nanoTime(), 8_999_999_999L));
    }

    private static String randomEmail() {
        return "test-" + UUID.randomUUID() + "@example.com";
    }
}
