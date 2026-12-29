package com.teamwell.backend.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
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

class CompanyCodeServiceTest {

    private static final AuthenticatedAccount ADMIN =
            new AuthenticatedAccount(12L, 34L, AccountRole.COMPANY_ADMIN);

    private final AccountRepository accountRepository = mock(AccountRepository.class);
    private final CompanyService service = new CompanyService(accountRepository);
    private final Account account = mock(Account.class);

    @BeforeEach
    void setUp() {
        when(accountRepository.findById(ADMIN.accountId())).thenReturn(Optional.of(account));
        when(account.getRole()).thenReturn(AccountRole.COMPANY_ADMIN);
    }

    @Test
    @DisplayName("UT-BE-CORP-014 인사 담당자는 자기 기업의 코드와 이름을 조회한다")
    void returnsOwnCompanyDetails() {
        Employee employee = mock(Employee.class);
        Company company = mock(Company.class);
        when(account.getEmployee()).thenReturn(employee);
        when(employee.isActive()).thenReturn(true);
        when(employee.getCompany()).thenReturn(company);
        when(company.getId()).thenReturn(40L);
        when(company.getCompanyCode()).thenReturn("TW-12AB-34CD");
        when(company.getName()).thenReturn("TeamWell 테스트 기업");

        CompanyMeResponse response = service.getMyCompany(ADMIN);

        assertThat(response).isEqualTo(new CompanyMeResponse(40L, "TW-12AB-34CD", "TeamWell 테스트 기업"));
    }

    @Test
    @DisplayName("UT-BE-CORP-015 기업에 연결되지 않은 계정은 기업 코드가 null이다")
    void returnsNullWhenNotAffiliated() {
        when(account.getEmployee()).thenReturn(null);

        assertThat(service.getMyCompany(ADMIN)).isEqualTo(new CompanyMeResponse(null, null, null));
    }

    @Test
    @DisplayName("UT-BE-CORP-016 인사 담당자가 아니면 기업 코드를 조회할 수 없다")
    void rejectsNonCompanyAdmin() {
        when(account.getRole()).thenReturn(AccountRole.EMPLOYEE);

        assertThatThrownBy(() -> service.getMyCompany(ADMIN))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.FORBIDDEN);
    }
}
