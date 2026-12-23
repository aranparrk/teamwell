package com.teamwell.backend.ops;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import com.teamwell.backend.account.AccountRole;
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

/** API-OPS-004의 권한 검사와 응답 형식을 검증한다. */
@SpringBootTest
@AutoConfigureMockMvc
class OpsInvitationControllerTest {

    private static final String URL = "/api/v1/ops/companies/10/invitation";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private InvitationResendService service;

    @Test
    @WithAuthenticatedAccount(role = AccountRole.OPERATOR)
    @DisplayName("API-OPS-004 운영자는 발송 결과를 data로 받는다")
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
    @DisplayName("API-OPS-004 재발송 제한에 걸리면 429")
    void returnsTooManyRequests() throws Exception {
        when(service.resend(eq(10L), any())).thenThrow(new BusinessException(ErrorCode.RATE_LIMITED));

        mvc.perform(post(URL))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"));
    }

    @Test
    @WithAuthenticatedAccount(role = AccountRole.EMPLOYEE)
    @DisplayName("API-OPS-004 운영자가 아니면 403")
    void rejectsNonOperator() throws Exception {
        mvc.perform(post(URL))
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("API-OPS-004 로그인하지 않으면 401")
    void rejectsAnonymous() throws Exception {
        mvc.perform(post(URL))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(service);
    }
}
