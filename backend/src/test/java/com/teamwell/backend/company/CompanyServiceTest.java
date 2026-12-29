package com.teamwell.backend.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CompanyServiceTest {

    private static final AuthenticatedAccount ADMIN =
            new AuthenticatedAccount(12L, 34L, AccountRole.COMPANY_ADMIN);

    private final AccountRepository accountRepository = mock(AccountRepository.class);
    private final CompanyService service = new CompanyService(accountRepository);

    private Account account;
    private Employee employee;
    private Company company;

    @BeforeEach
    void setUp() {
        account = mock(Account.class);
        employee = mock(Employee.class);
        company = mock(Company.class);
        when(accountRepository.findById(ADMIN.accountId())).thenReturn(Optional.of(account));
        when(account.getRole()).thenReturn(AccountRole.COMPANY_ADMIN);
        when(account.getEmployee()).thenReturn(employee);
        when(employee.isActive()).thenReturn(true);
        when(employee.getCompany()).thenReturn(company);
        when(company.getId()).thenReturn(40L);
        when(company.getName()).thenReturn("팀웰 테스트 기업");
    }

    @Test
    @DisplayName("UT-BE-CORP-020 활성 인사 담당자는 소속 회사 정보를 조회한다")
    void returnsCompanyCodeForActiveCompanyAdmin() {
        when(company.getCompanyCode()).thenReturn("TW-12AB-34CD");

        CompanyMeResponse response = service.getMyCompany(ADMIN);

        assertThat(response).isEqualTo(
                new CompanyMeResponse(40L, "TW-12AB-34CD", "팀웰 테스트 기업"));
        verify(accountRepository).findById(ADMIN.accountId());
    }

    @Test
    @DisplayName("UT-BE-CORP-030 회사 코드가 발급되지 않았으면 null을 반환한다")
    void returnsNullWhenCompanyCodeHasNotBeenIssued() {
        when(company.getCompanyCode()).thenReturn(null);

        CompanyMeResponse response = service.getMyCompany(ADMIN);

        assertThat(response.companyId()).isEqualTo(40L);
        assertThat(response.companyName()).isEqualTo("팀웰 테스트 기업");
        assertThat(response.companyCode()).isNull();
    }

    @Test
    @DisplayName("UT-BE-CORP-064 인사 담당자가 아니면 기업 정보를 조회할 수 없다")
    void rejectsNonCompanyAdminPrincipal() {
        AuthenticatedAccount employeePrincipal =
                new AuthenticatedAccount(ADMIN.accountId(), ADMIN.sessionId(), AccountRole.EMPLOYEE);

        assertThatThrownBy(() -> service.getMyCompany(employeePrincipal))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);
        verifyNoInteractions(accountRepository);
    }

    @Test
    @DisplayName("UT-BE-CORP-065 계정이 없으면 인증 오류를 반환한다")
    void rejectsMissingAccount() {
        when(accountRepository.findById(ADMIN.accountId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getMyCompany(ADMIN))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.AUTH_REQUIRED);
    }

    @Test
    @DisplayName("UT-BE-CORP-066 저장된 권한이 바뀌었거나 임직원이 비활성이면 거부한다")
    void rejectsChangedRoleOrInactiveEmployee() {
        when(account.getRole()).thenReturn(AccountRole.EMPLOYEE);
        assertForbidden();

        when(account.getRole()).thenReturn(AccountRole.COMPANY_ADMIN);
        when(employee.isActive()).thenReturn(false);
        assertForbidden();
    }

    private void assertForbidden() {
        assertThatThrownBy(() -> service.getMyCompany(ADMIN))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);
    }
}
