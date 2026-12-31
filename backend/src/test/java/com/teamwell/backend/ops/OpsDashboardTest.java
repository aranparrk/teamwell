package com.teamwell.backend.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.ops.dto.DashboardMetricsResponse;
import com.teamwell.backend.ops.dto.UsageTrendResponse;
import com.teamwell.backend.support.WithAuthenticatedAccount;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * 운영 대시보드(API-OPS-001~003) 테스트. 집계가 SQL에 있어 실제 MySQL로 확인한다.
 * 전체 기업·계정을 세므로, 이미 있던 데이터에 흔들리지 않게 넣기 전과 후의 차이를 본다. 모든 값은 명백한 가짜다(COM-08).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional  // 테스트가 끝나면 넣은 데이터를 되돌린다.
@WithAuthenticatedAccount(role = AccountRole.OPERATOR)
class OpsDashboardTest {

    private static final String URL = "/api/v1/ops/dashboard";
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OpsDashboardService dashboardService;

    private Long operatorId;

    @BeforeEach
    void setUp() {
        operatorId = insertAccount(null, "OPERATOR", utcNow());
    }

    @Test
    @DisplayName("UT-BE-OPS-052 가입 대기와 초대 조치 필요 기업을 나눠서 센다")
    void countsPendingAndActionRequired() {
        DashboardMetricsResponse before = dashboardService.getMetrics();

        LocalDateTime valid = utcNow().plusMinutes(20);
        LocalDateTime expired = utcNow().minusMinutes(1);
        insertInvitation(insertEmployee(insertCompany("대기", utcNow())), "SENT", valid);
        insertInvitation(insertEmployee(insertCompany("발송중", utcNow())), "PENDING", valid);
        insertInvitation(insertEmployee(insertCompany("실패", utcNow())), "FAILED", valid);
        insertInvitation(insertEmployee(insertCompany("만료", utcNow())), "SENT", expired);
        // 가입을 마친 기업은 전체에만 들어간다.
        Long joinedId = insertEmployee(insertCompany("완료", utcNow()));
        insertInvitation(joinedId, "SENT", expired);
        insertAccount(joinedId, "COMPANY_ADMIN", utcNow());

        DashboardMetricsResponse after = dashboardService.getMetrics();
        assertThat(after.totalCompanies() - before.totalCompanies()).isEqualTo(5);
        assertThat(after.pendingCompanies() - before.pendingCompanies()).isEqualTo(1);
        assertThat(after.actionRequiredCompanies() - before.actionRequiredCompanies()).isEqualTo(3);
    }

    @Test
    @DisplayName("UT-BE-OPS-053 기업이 없으면 지표는 모두 0이고 최근 등록 기업은 빈 목록이다")
    void returnsZeroWithoutCompanies() throws Exception {
        deleteAllCompanies();

        mvc.perform(get(URL + "/metrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCompanies").value(0))
                .andExpect(jsonPath("$.data.pendingCompanies").value(0))
                .andExpect(jsonPath("$.data.actionRequiredCompanies").value(0));
        mvc.perform(get(URL + "/recent-companies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(empty()));
    }

    @Test
    @DisplayName("UT-BE-OPS-054 최근 6개월 월말 기준 누적 가입자를 세고 운영자·비활성·소속 해제 계정은 뺀다")
    void countsRegisteredAccountsByMonth() throws Exception {
        List<UsageTrendResponse> before = dashboardService.getUsageTrends();
        Long companyId = insertCompany("가입자", monthStart(7));

        // 3달 전 1일 0시(한국 시간)에 가입한 사람은 그 달부터, 1초 전에 가입한 사람은 4달 전부터 센다.
        insertAccount(insertEmployee(companyId), "EMPLOYEE", monthStart(3));
        insertAccount(insertEmployee(companyId), "EMPLOYEE", monthStart(3).minusSeconds(1));
        insertAccount(null, "OPERATOR", monthStart(6));
        // 2달 전에 비활성화된 계정은 3달 전까지만 센다.
        Long disabledId = insertAccount(insertEmployee(companyId), "EMPLOYEE", monthStart(6));
        jdbcTemplate.update("UPDATE accounts SET disabled_at = ? WHERE id = ?", monthStart(2), disabledId);
        // 지난달에 퇴사한 계정은 2달 전까지만 센다.
        insertHistory(insertAccount(null, "EMPLOYEE", monthStart(6)), companyId, monthStart(1));
        // 지난달에 퇴사하고 다시 소속된 계정은 지난달에는 빠지고 이번 달에 다시 들어온다.
        insertHistory(insertAccount(insertEmployee(companyId), "EMPLOYEE", monthStart(6)), companyId, monthStart(1));

        List<UsageTrendResponse> after = dashboardService.getUsageTrends();
        YearMonth thisMonth = YearMonth.now(SEOUL);
        assertThat(after).extracting(UsageTrendResponse::yearMonth).containsExactlyElementsOf(
                IntStream.rangeClosed(0, 5).mapToObj(i -> thisMonth.minusMonths(5 - i).toString()).toList());
        assertThat(IntStream.range(0, 6).mapToObj(i ->
                after.get(i).registeredAccountCount() - before.get(i).registeredAccountCount()))
                .containsExactly(3L, 4L, 5L, 4L, 2L, 3L);

        mvc.perform(get(URL + "/usage-trends"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(6))
                .andExpect(jsonPath("$.data[5].yearMonth").value(thisMonth.toString()))
                .andExpect(jsonPath("$.data[5].registeredAccountCount")
                        .value(after.get(5).registeredAccountCount().intValue()));
    }

    @Test
    @DisplayName("UT-BE-OPS-055 운영자가 아니면 운영 대시보드를 볼 수 없다")
    void rejectsNonOperator() throws Exception {
        for (AccountRole role : List.of(
                AccountRole.COMPANY_ADMIN, AccountRole.HEALTH_MANAGER, AccountRole.EMPLOYEE)) {
            SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                    new AuthenticatedAccount(1L, 1L, role), null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));

            for (String path : List.of("/metrics", "/usage-trends", "/recent-companies")) {
                mvc.perform(get(URL + path))
                        .andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
            }
        }
    }

    @Test
    @DisplayName("UT-BE-OPS-076 최근 등록 기업은 최신순으로 5개까지만 주고 가입·초대 상태를 함께 준다")
    void returnsFiveLatestCompanies() throws Exception {
        // 이미 있는 기업보다 뒤에 오도록 등록일을 미래로 둔다.
        LocalDateTime base = LocalDateTime.of(2099, 1, 1, 0, 0);
        for (int day = 0; day < 4; day++) {
            insertCompany("기업" + day, base.plusDays(day));
        }
        insertInvitation(insertEmployee(insertCompany("대기", base.plusDays(4))), "SENT", utcNow().plusMinutes(20));
        Long joinedId = insertEmployee(insertCompany("완료", base.plusDays(5)));
        insertInvitation(joinedId, "SENT", utcNow().minusMinutes(1));
        insertAccount(joinedId, "COMPANY_ADMIN", utcNow());

        mvc.perform(get(URL + "/recent-companies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].companyName").value(contains(
                        "가짜 완료", "가짜 대기", "가짜 기업3", "가짜 기업2", "가짜 기업1")))
                .andExpect(jsonPath("$.data[*].signupStatus").value(contains(
                        "COMPLETED", "PENDING", "PENDING", "PENDING", "PENDING")))
                .andExpect(jsonPath("$.data[*].invitationStatus").value(contains(
                        nullValue(), is("SENT"), is("NOT_SENT"), is("NOT_SENT"), is("NOT_SENT"))))
                .andExpect(jsonPath("$.data[0].createdAt").value("2099-01-06T00:00:00Z"));
    }

    /** 다른 테이블이 기업을 참조하므로 외래키 검사를 잠깐 끄고 지운다. 테스트가 끝나면 되돌려진다. */
    private void deleteAllCompanies() {
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 0");
        try {
            jdbcTemplate.update("DELETE FROM companies");
        } finally {
            jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 1");
        }
    }

    /** 몇 달 전 1일 0시(한국 시간)를 DB에 넣을 UTC 시각으로 바꾼다. */
    private static LocalDateTime monthStart(int monthsAgo) {
        return YearMonth.now(SEOUL).minusMonths(monthsAgo).atDay(1).atStartOfDay(SEOUL)
                .withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    private Long insertCompany(String suffix, LocalDateTime createdAt) {
        String businessNumber = String.valueOf(1_000_000_000L + Math.floorMod(System.nanoTime(), 8_999_999_999L));
        jdbcTemplate.update("INSERT INTO companies (name, business_registration_no, created_at) VALUES (?, ?, ?)",
                "가짜 " + suffix, businessNumber, createdAt);
        return lastInsertId();
    }

    private Long insertEmployee(Long companyId) {
        jdbcTemplate.update("INSERT INTO employees (company_id, employee_no, name) VALUES (?, ?, '테스트 직원')",
                companyId, UUID.randomUUID().toString());
        return lastInsertId();
    }

    private void insertInvitation(Long employeeId, String deliveryStatus, LocalDateTime expiresAt) {
        jdbcTemplate.update("INSERT INTO company_invitations "
                        + "(employee_id, invited_by_account_id, email, token_hash, delivery_status, expires_at) "
                        + "VALUES (?, ?, 'invited@example.com', UNHEX(SHA2(?, 256)), ?, ?)",
                employeeId, operatorId, UUID.randomUUID().toString(), deliveryStatus, expiresAt);
    }

    private Long insertAccount(Long employeeId, String role, LocalDateTime createdAt) {
        jdbcTemplate.update("INSERT INTO accounts (employee_id, email, password_hash, role, created_at) "
                        + "VALUES (?, ?, 'test-only-hash', ?, ?)",
                employeeId, "test-" + UUID.randomUUID() + "@example.com", role, createdAt);
        return lastInsertId();
    }

    /** 이 계정이 예전 명부에서 퇴사한 기록을 남긴다. */
    private void insertHistory(Long accountId, Long companyId, LocalDateTime endedAt) {
        Long formerEmployeeId = insertEmployee(companyId);
        jdbcTemplate.update("UPDATE employees SET ended_at = ? WHERE id = ?", endedAt, formerEmployeeId);
        jdbcTemplate.update("INSERT INTO employee_affiliation_history (employee_id, account_id, ended_at) "
                + "VALUES (?, ?, ?)", formerEmployeeId, accountId, endedAt);
    }

    private Long lastInsertId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private static LocalDateTime utcNow() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }
}
