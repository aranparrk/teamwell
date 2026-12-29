package com.teamwell.backend.ops;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import com.teamwell.backend.ops.dto.InvitationSendResponse;
import com.teamwell.backend.support.WithAuthenticatedAccount;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/** API-OPS-004의 권한 검사와 응답 형식을 검증한다. */
@SpringBootTest
@AutoConfigureMockMvc
class OpsInvitationControllerTest {

    private static final String URL = "/api/v1/ops/companies/10/invitation";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private InvitationResendService service;

    @MockitoBean
    private OpsCompanyService opsCompanyService;

    @Test
    @WithAuthenticatedAccount(role = AccountRole.OPERATOR)
    @DisplayName("UT-BE-OPS-013 운영자 재발송 응답")
    void returnsResultToOperator() throws Exception {
        when(service.resend(eq(10L), any()))
                .thenReturn(new InvitationSendResponse(10L, "SENT", Instant.parse("2026-12-23T00:00:00Z")));

        mvc.perform(post(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.companyId").value(10))
                .andExpect(jsonPath("$.data.invitationStatus").value("SENT"))
                .andExpect(jsonPath("$.data.sentAt").value("2026-12-23T00:00:00Z"));
    }

    @Test
    @WithAuthenticatedAccount(role = AccountRole.OPERATOR)
    @DisplayName("UT-BE-OPS-014 재발송 제한 응답")
    void returnsTooManyRequests() throws Exception {
        when(service.resend(eq(10L), any())).thenThrow(new BusinessException(ErrorCode.RATE_LIMITED));

        mvc.perform(post(URL))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"));
    }

    @Test
    @WithAuthenticatedAccount(role = AccountRole.EMPLOYEE)
    @DisplayName("UT-BE-OPS-015 운영자가 아닌 사용자 요청")
    void rejectsNonOperator() throws Exception {
        for (AccountRole role : List.of(
                AccountRole.COMPANY_ADMIN,
                AccountRole.HEALTH_MANAGER,
                AccountRole.EMPLOYEE
        )) {
            SecurityContextHolder.getContext().setAuthentication(
                    UsernamePasswordAuthenticationToken.authenticated(
                            new AuthenticatedAccount(1L, 1L, role),
                            null,
                            List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))
                    )
            );

            mvc.perform(post(URL))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/v1/ops/companies/validation")
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                            .content(validCompanyRequest()))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/v1/ops/companies")
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                            .content(validCompanyRequest()))
                    .andExpect(status().isForbidden());
        }

        verifyNoInteractions(service);
        verifyNoInteractions(opsCompanyService);
    }

    @Test
    @DisplayName("UT-BE-OPS-016 비로그인 사용자 요청")
    void rejectsAnonymous() throws Exception {
        mvc.perform(post(URL))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/ops/companies/validation")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(validCompanyRequest()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/ops/companies")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(validCompanyRequest()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(service);
        verifyNoInteractions(opsCompanyService);
    }

    private String validCompanyRequest() {
        return """
                {
                  "companyName": "테스트 기업",
                  "businessNumber": "123-45-67890",
                  "firstAdminName": "테스트 담당자",
                  "firstAdminEmail": "admin@example.com",
                  "firstAdminEmployeeNo": "TEST001"
                }
                """;
    }
}
