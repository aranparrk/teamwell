package com.teamwell.backend.ops;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthenticatedAccount;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * 기업 목록 조회(API-OPS-007)와 운영자 권한 테스트. 상태 계산과 검색이 SQL에 있어 실제 MySQL로 확인한다.
 * 다른 기업이 이미 있어도 결과가 섞이지 않게 테스트마다 다른 이름으로 검색한다. 모든 값은 명백한 가짜다(COM-08).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional  // 테스트가 끝나면 넣은 데이터를 되돌린다.
@WithAuthenticatedAccount(role = AccountRole.OPERATOR)
class OpsCompanyListTest {

    private static final String URL = "/api/v1/ops/companies";
    private static final LocalDateTime BASE = LocalDateTime.of(2026, 12, 1, 0, 0);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String prefix;
    private Long operatorId;
    private int sequence;

    @BeforeEach
    void setUp() {
        prefix = "가짜" + UUID.randomUUID().toString().substring(0, 8);
        jdbcTemplate.update("INSERT INTO accounts (email, password_hash, role) VALUES (?, 'test-only-hash', 'OPERATOR')",
                randomEmail());
        operatorId = lastInsertId();
    }

    @Test
    @DisplayName("UT-BE-OPS-064 기업 목록은 초대·가입 상태를 계산해 최근 등록순으로 준다")
    void returnsCompaniesWithStatusInLatestOrder() throws Exception {
        insertEveryStatus();

        search("")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCount").value(6))
                .andExpect(jsonPath("$.data.totalPages").value(1))
                .andExpect(jsonPath("$.data.items[*].companyName").value(contains(
                        name("완료"), name("취소"), name("만료"), name("실패"), name("대기"), name("발송중"))))
                .andExpect(jsonPath("$.data.items[*].invitationStatus").value(contains(
                        nullValue(), is("NOT_SENT"), is("EXPIRED"), is("FAILED"), is("SENT"), is("NOT_SENT"))))
                .andExpect(jsonPath("$.data.items[0].signupStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.data.items[4].signupStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.items[4].companyCode").value(nullValue()))
                .andExpect(jsonPath("$.data.items[4].firstAdminName").value("테스트 담당자"))
                .andExpect(jsonPath("$.data.items[4].firstAdminEmail").value("invited@example.com"))
                .andExpect(jsonPath("$.data.items[4].createdAt").value("2026-12-02T00:00:00Z"));
    }

    @Test
    @DisplayName("UT-BE-OPS-047 기업 목록을 가입 상태와 초대 상태로 거른다")
    void filtersByStatus() throws Exception {
        insertEveryStatus();

        expectNames("&status=PENDING", "대기");
        expectNames("&status=COMPLETED", "완료");
        expectNames("&status=INVITE_REQUIRED", "취소", "만료", "실패", "발송중");
        expectNames("&status=INVITE_REQUIRED&inviteStatus=NOT_SENT", "취소", "발송중");
        expectNames("&status=INVITE_REQUIRED&inviteStatus=FAILED", "실패");
        expectNames("&status=INVITE_REQUIRED&inviteStatus=EXPIRED", "만료");
        // 다른 status와 함께 온 하위 필터는 무시한다.
        expectNames("&status=PENDING&inviteStatus=FAILED", "대기");
    }

    @Test
    @DisplayName("UT-BE-OPS-065 재발송한 기업은 가장 최근 초대로 상태를 정하고 한 번만 나온다")
    void usesLatestInvitation() throws Exception {
        Long employeeId = insertFirstAdmin(insertCompany("재발송", null));
        insertInvitation(employeeId, "FAILED", BASE, true);
        insertInvitation(employeeId, "SENT", utcNow().plusMinutes(20), false);

        search("")
                .andExpect(jsonPath("$.data.totalCount").value(1))
                .andExpect(jsonPath("$.data.items[0].invitationStatus").value("SENT"));
    }

    @Test
    @DisplayName("UT-BE-OPS-066 사업자등록번호는 하이픈이 있어도 찾고 기업코드로도 찾는다")
    void searchesByBusinessNumberAndCompanyCode() throws Exception {
        String code = "TW-" + UUID.randomUUID().toString().substring(0, 8);
        Long companyId = insertCompany("검색", code);
        String number = jdbcTemplate.queryForObject(
                "SELECT business_registration_no FROM companies WHERE id = ?", String.class, companyId);
        String hyphenated = number.substring(0, 3) + "-" + number.substring(3, 5) + "-" + number.substring(5);

        for (String keyword : new String[] {number, hyphenated, code}) {
            mvc.perform(get(URL).param("keyword", keyword))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.items[*].companyId").value(contains(companyId.intValue())));
        }
    }

    @Test
    @DisplayName("UT-BE-OPS-067 요청한 페이지와 전체 건수·쪽수를 준다")
    void paginates() throws Exception {
        insertEveryStatus();

        search("&page=1&size=4")
                .andExpect(jsonPath("$.data.items[*].companyName").value(contains(name("대기"), name("발송중"))))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(4))
                .andExpect(jsonPath("$.data.totalCount").value(6))
                .andExpect(jsonPath("$.data.totalPages").value(2));
    }

    @Test
    @DisplayName("UT-BE-OPS-048 검색 결과가 없으면 오류가 아니라 빈 목록을 준다")
    void returnsEmptyListWhenNothingMatches() throws Exception {
        insertCompany("있는기업", null);

        mvc.perform(get(URL).param("keyword", prefix + "없는기업"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").value(empty()))
                .andExpect(jsonPath("$.data.totalCount").value(0))
                .andExpect(jsonPath("$.data.totalPages").value(0));
    }

    @Test
    @DisplayName("UT-BE-OPS-049 size가 100을 넘거나 없는 status 값이면 거절한다")
    void rejectsInvalidQuery() throws Exception {
        for (String query : new String[] {"size=101", "size=0", "page=-1", "status=UNKNOWN",
                "status=INVITE_REQUIRED&inviteStatus=SENT"}) {
            mvc.perform(get(URL + "?" + query))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        }
    }

    @Test
    @DisplayName("UT-BE-OPS-051 운영자가 아니면 기업 목록·상세·수정을 쓸 수 없다")
    void rejectsNonOperator() throws Exception {
        Long companyId = insertCompany("권한", null);

        for (AccountRole role : List.of(
                AccountRole.COMPANY_ADMIN, AccountRole.HEALTH_MANAGER, AccountRole.EMPLOYEE)) {
            SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                    new AuthenticatedAccount(1L, 1L, role), null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));

            for (RequestBuilder request : List.of(
                    get(URL),
                    get(URL + "/{companyId}", companyId),
                    patch(URL + "/{companyId}", companyId).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"companyName\": \"새 기업명\"}"))) {
                mvc.perform(request)
                        .andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
            }
        }
    }

    /** 뒤에 넣은 기업일수록 등록일이 하루씩 늦다. */
    private void insertEveryStatus() {
        LocalDateTime valid = utcNow().plusMinutes(20);
        LocalDateTime expired = utcNow().minusMinutes(1);
        insertInvitation(insertFirstAdmin(insertCompany("발송중", null)), "PENDING", valid, false);
        insertInvitation(insertFirstAdmin(insertCompany("대기", null)), "SENT", valid, false);
        insertInvitation(insertFirstAdmin(insertCompany("실패", null)), "FAILED", valid, false);
        insertInvitation(insertFirstAdmin(insertCompany("만료", null)), "SENT", expired, false);
        insertInvitation(insertFirstAdmin(insertCompany("취소", null)), "SENT", valid, true);

        Long joinedAdminId = insertFirstAdmin(
                insertCompany("완료", "TW-" + UUID.randomUUID().toString().substring(0, 8)));
        insertInvitation(joinedAdminId, "SENT", expired, false);
        jdbcTemplate.update("INSERT INTO accounts (employee_id, email, password_hash, role) "
                + "VALUES (?, ?, 'test-only-hash', 'COMPANY_ADMIN')", joinedAdminId, randomEmail());
    }

    private Long insertCompany(String suffix, String companyCode) {
        String businessNumber = String.valueOf(1_000_000_000L + Math.floorMod(System.nanoTime(), 8_999_999_999L));
        jdbcTemplate.update("INSERT INTO companies (name, business_registration_no, company_code, created_at) "
                + "VALUES (?, ?, ?, ?)", name(suffix), businessNumber, companyCode, BASE.plusDays(sequence++));
        return lastInsertId();
    }

    private Long insertFirstAdmin(Long companyId) {
        jdbcTemplate.update("INSERT INTO employees (company_id, employee_no, name) VALUES (?, 'TEST001', '테스트 담당자')",
                companyId);
        return lastInsertId();
    }

    private void insertInvitation(Long employeeId, String deliveryStatus, LocalDateTime expiresAt, boolean revoked) {
        jdbcTemplate.update("INSERT INTO company_invitations "
                        + "(employee_id, invited_by_account_id, email, token_hash, delivery_status, expires_at, revoked_at) "
                        + "VALUES (?, ?, 'invited@example.com', UNHEX(SHA2(?, 256)), ?, ?, ?)",
                employeeId, operatorId, UUID.randomUUID().toString(), deliveryStatus, expiresAt,
                revoked ? utcNow() : null);
    }

    private ResultActions search(String query) throws Exception {
        return mvc.perform(get(URL + "?keyword={keyword}" + query, prefix));
    }

    private void expectNames(String query, String... suffixes) throws Exception {
        String[] names = Arrays.stream(suffixes).map(this::name).toArray(String[]::new);
        search(query)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].companyName").value(contains(names)));
    }

    private String name(String suffix) {
        return prefix + " " + suffix;
    }

    private Long lastInsertId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private static LocalDateTime utcNow() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    private static String randomEmail() {
        return "test-" + UUID.randomUUID() + "@example.com";
    }
}
