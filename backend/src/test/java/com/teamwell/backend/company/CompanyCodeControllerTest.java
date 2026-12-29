package com.teamwell.backend.company;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthenticatedAccount;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class CompanyCodeControllerTest {

    private final CompanyService service = mock(CompanyService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new CompanyController(service))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("UT-BE-CORP-013 GET companies me returns the authenticated company's code")
    void returnsCompanyCode() throws Exception {
        AuthenticatedAccount principal = new AuthenticatedAccount(12L, 34L, AccountRole.COMPANY_ADMIN);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                principal, null, java.util.List.of(new SimpleGrantedAuthority("ROLE_COMPANY_ADMIN"))));
        when(service.getMyCompany(any())).thenReturn(new CompanyMeResponse(40L, "TW-12AB-34CD", "Example Corp"));

        mvc.perform(get("/api/v1/companies/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companyId").value(40))
                .andExpect(jsonPath("$.companyCode").value("TW-12AB-34CD"))
                .andExpect(jsonPath("$.companyName").value("Example Corp"));
    }
}
