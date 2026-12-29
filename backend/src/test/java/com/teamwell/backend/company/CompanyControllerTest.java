package com.teamwell.backend.company;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.global.error.GlobalExceptionHandler;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import com.teamwell.backend.support.WithAuthenticatedAccount;
import org.springframework.context.annotation.Import;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(CompanyController.class)
@Import(GlobalExceptionHandler.class)
class CompanyControllerTest {

    private static final String URL = "/api/v1/companies/me";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CompanyService service;

    @Test
    @WithAuthenticatedAccount(role = AccountRole.COMPANY_ADMIN)
    @DisplayName("UT-BE-CORP-013 회사 관리자는 본인 소속 회사 정보를 조회한다")
    void returnsMyCompanyCode() throws Exception {
        when(service.getMyCompany(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new CompanyMeResponse(40L, "TW-12AB-34CD", "팀웰 테스트 기업"));

        mvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.companyId").value(40))
                .andExpect(jsonPath("$.data.companyCode").value("TW-12AB-34CD"))
                .andExpect(jsonPath("$.data.companyName").value("팀웰 테스트 기업"));
    }

    @Test
    @WithAuthenticatedAccount(role = AccountRole.COMPANY_ADMIN)
    @DisplayName("UT-BE-CORP-014 미발급 회사 코드는 null로 반환한다")
    void returnsNullCompanyCode() throws Exception {
        when(service.getMyCompany(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new CompanyMeResponse(40L, null, "팀웰 테스트 기업"));

        mvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.companyCode").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.companyId").value(40))
                .andExpect(jsonPath("$.data.companyName").value("팀웰 테스트 기업"));
    }

    @Test
    @WithAuthenticatedAccount(role = AccountRole.EMPLOYEE)
    @DisplayName("UT-BE-CORP-015 회사 관리자가 아니면 접근을 거부한다")
    void returnsForbiddenForNonCompanyAdmin() throws Exception {
        when(service.getMyCompany(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new BusinessException(ErrorCode.FORBIDDEN));

        mvc.perform(get(URL))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        verify(service).getMyCompany(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("UT-BE-CORP-028 비로그인 사용자는 접근할 수 없다")
    void rejectsAnonymous() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    @WithAuthenticatedAccount(role = AccountRole.COMPANY_ADMIN)
    @DisplayName("UT-BE-CORP-029 저장된 역할이 바뀌면 접근을 거부한다")
    void returnsForbiddenWhenPersistedRoleChanged() throws Exception {
        when(service.getMyCompany(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new BusinessException(ErrorCode.FORBIDDEN));

        mvc.perform(get(URL))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }
}
