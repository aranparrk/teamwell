
package com.teamwell.backend.ops;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import com.teamwell.backend.global.error.GlobalExceptionHandler;
import com.teamwell.backend.ops.dto.CompanyRegistrationResponse;
import com.teamwell.backend.ops.dto.CompanyValidationRequest;
import com.teamwell.backend.ops.dto.CompanyValidationResponse;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * API-OPS-005, API-OPS-006의 HTTP 요청 및 응답을 검증한다.
 * Service는 Mockito로 대체하여 Controller의 역할만 확인한다.
 */
class OpsCompanyControllerTest {

    private static final Long OPERATOR_ACCOUNT_ID = 1L;

    private final OpsCompanyService service = mock(OpsCompanyService.class);

    private MockMvc mvc;

    private AuthenticatedAccount authenticatedAccount;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders
                .standaloneSetup(new OpsCompanyController(
                        service, mock(OpsCompanyListService.class), mock(OpsCompanyDetailService.class)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(
                        new AuthenticationPrincipalArgumentResolver()
                )
                .build();

        authenticatedAccount = new AuthenticatedAccount(
                OPERATOR_ACCOUNT_ID,
                100L,
                AccountRole.OPERATOR
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    /**
     * API-OPS-005
     * 정상적인 기업 등록 사전 검증 요청은 200과 data 응답을 반환한다.
     */
    @Test
    @DisplayName("UT-BE-OPS-020 기업 등록 사전 검증 성공")
    void returnsValidationResponseInData() throws Exception {
        when(service.validateCompany(any(CompanyValidationRequest.class)))
                .thenReturn(
                        new CompanyValidationResponse(
                                true,
                                true,
                                "등록 가능한 기업입니다."
                        )
                );

        mvc.perform(post("/api/v1/ops/companies/validation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequestJson()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.valid").value(true))
                .andExpect(jsonPath("$.data.businessNumberAvailable").value(true))
                .andExpect(jsonPath("$.data.message")
                        .value("등록 가능한 기업입니다."));

        verify(service).validateCompany(any(CompanyValidationRequest.class));
    }

    @Test
    @DisplayName("UT-BE-OPS-022 중복 사업자등록번호 응답")
    void returnsConflictForDuplicateValidation() throws Exception {
        when(service.validateCompany(any(CompanyValidationRequest.class)))
                .thenThrow(new BusinessException(
                        ErrorCode.DUPLICATE_RESOURCE, "이미 등록된 사업자등록번호입니다."));

        mvc.perform(post("/api/v1/ops/companies/validation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequestJson()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_RESOURCE"));
    }

    /**
     * API-OPS-005
     * 필수값이 누락되면 Service를 호출하지 않고 400을 반환한다.
     */
    @Test
    @DisplayName("UT-BE-OPS-021 사전 검증 필수값 누락")
    void rejectsMissingRequiredFields() throws Exception {
        mvc.perform(post("/api/v1/ops/companies/validation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        verify(service, never())
                .validateCompany(any(CompanyValidationRequest.class));
    }

    /**
     * API-OPS-005
     * 사업자등록번호 및 이메일 형식이 잘못되면 400을 반환한다.
     */
    @Test
    @DisplayName("UT-BE-OPS-019 사전 검증 입력 형식 오류")
    void rejectsInvalidFormats() throws Exception {
        mvc.perform(post("/api/v1/ops/companies/validation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "테스트 기업",
                                  "businessNumber": "12345A7890",
                                  "firstAdminName": "테스트 담당자",
                                  "firstAdminEmail": "invalid-email",
                                  "firstAdminEmployeeNo": "TEST001"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verify(service, never())
                .validateCompany(any(CompanyValidationRequest.class));
    }

    /**
     * API-OPS-006
     * 운영자가 기업 등록을 요청하면 201과 등록 결과를 반환한다.
     * 인증된 운영자 정보가 Service까지 전달되는지도 확인한다.
     */
    @Test
    @DisplayName("UT-BE-OPS-033 기업 등록 성공 응답")
    void registersCompanyAndReturnsCreatedResponse() throws Exception {
        authenticateOperator();

        when(service.saveCompanyAndFirstAdmin(
                any(CompanyValidationRequest.class),
                eq(authenticatedAccount)
        )).thenReturn(
                new CompanyRegistrationResponse(
                        10L,
                        "테스트 기업",
                        "SENT",
                        "PENDING",
                        null
                )
        );

        mvc.perform(post("/api/v1/ops/companies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequestJson()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.companyId").value(10))
                .andExpect(jsonPath("$.data.companyName").value("테스트 기업"))
                .andExpect(jsonPath("$.data.invitationStatus").value("SENT"))
                .andExpect(jsonPath("$.data.signupStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.companyCode").doesNotExist());

        verify(service).saveCompanyAndFirstAdmin(
                any(CompanyValidationRequest.class),
                eq(authenticatedAccount)
        );
    }

    /**
     * API-OPS-006
     * 필수값이 누락된 기업 등록 요청은 Service에 전달하지 않는다.
     */
    @Test
    @DisplayName("UT-BE-OPS-034 기업 등록 필수값 누락")
    void rejectsMissingCompanyRegistrationFields() throws Exception {
        authenticateOperator();

        mvc.perform(post("/api/v1/ops/companies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        verify(service, never()).saveCompanyAndFirstAdmin(
                any(CompanyValidationRequest.class),
                any(AuthenticatedAccount.class)
        );
    }

    /**
     * API-OPS-006
     * 사업자등록번호가 중복되면 409 응답을 반환한다.
     */
    @Test
    @DisplayName("UT-BE-OPS-035 중복 사업자등록번호 오류 응답")
    void returnsConflictForDuplicateBusinessNumber() throws Exception {
        authenticateOperator();

        when(service.saveCompanyAndFirstAdmin(
                any(CompanyValidationRequest.class),
                eq(authenticatedAccount)
        )).thenThrow(
                new BusinessException(
                        ErrorCode.DUPLICATE_RESOURCE,
                        "이미 등록된 사업자등록번호입니다."
                )
        );

        mvc.perform(post("/api/v1/ops/companies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequestJson()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code")
                        .value("DUPLICATE_RESOURCE"));

        verify(service).saveCompanyAndFirstAdmin(
                any(CompanyValidationRequest.class),
                eq(authenticatedAccount)
        );
    }

    /**
     * 테스트 요청에서 운영자 인증 정보를 사용하도록 설정한다.
     */
    private void authenticateOperator() {
        SecurityContext context = SecurityContextHolder.createEmptyContext();

        context.setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        authenticatedAccount,
                        null,
                        java.util.List.of(
                                new SimpleGrantedAuthority("ROLE_OPERATOR")
                        )
                )
        );

        SecurityContextHolder.setContext(context);
    }

    /**
     * API 요청에 사용하는 정상 테스트 데이터.
     */
    private String validRequestJson() {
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
