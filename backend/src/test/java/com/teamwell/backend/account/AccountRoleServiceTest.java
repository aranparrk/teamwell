package com.teamwell.backend.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.company.Company;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AccountRoleServiceTest {

    private static final Long COMPANY_ID = 7L;
    private static final Long ADMIN_ID = 11L;
    private static final Long TARGET_ID = 12L;

    private final AccountRepository accountRepository = mock(AccountRepository.class);
    private final AuthSessionRepository authSessionRepository = mock(AuthSessionRepository.class);
    private final AccountRoleService service = new AccountRoleService(accountRepository, authSessionRepository);
    private final AuthenticatedAccount principal =
            new AuthenticatedAccount(ADMIN_ID, 101L, AccountRole.COMPANY_ADMIN);

    private Account admin;
    private Account target;
    private Employee adminEmployee;
    private Employee targetEmployee;
    private Company company;
    private final AtomicReference<AccountRole> targetRole = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        admin = mock(Account.class);
        target = mock(Account.class);
        adminEmployee = mock(Employee.class);
        targetEmployee = mock(Employee.class);
        company = mock(Company.class);

        when(accountRepository.findById(ADMIN_ID)).thenReturn(Optional.of(admin));
        when(admin.getRole()).thenReturn(AccountRole.COMPANY_ADMIN);
        when(admin.getEmployee()).thenReturn(adminEmployee);
        when(adminEmployee.isActive()).thenReturn(true);
        when(adminEmployee.getCompany()).thenReturn(company);
        when(company.getId()).thenReturn(COMPANY_ID);

        when(accountRepository.findByIdForRoleChange(TARGET_ID)).thenReturn(Optional.of(target));
        when(target.getId()).thenReturn(TARGET_ID);
        targetRole.set(AccountRole.EMPLOYEE);
        when(target.getRole()).thenAnswer(invocation -> targetRole.get());
        doAnswer(invocation -> {
            targetRole.set(invocation.getArgument(0));
            return null;
        }).when(target).changeRole(org.mockito.ArgumentMatchers.any());
        when(target.getEmployee()).thenReturn(targetEmployee);
        when(targetEmployee.getId()).thenReturn(22L);
        when(targetEmployee.isActive()).thenReturn(true);
        when(targetEmployee.getCompany()).thenReturn(company);
    }

    @Test
    @DisplayName("UT-BE-CORP-021 인사 담당자가 임직원을 보건 담당자로 바꾸고 기존 세션을 폐기한다")
    void changesRoleAndRevokesSessions() {
        when(accountRepository.lockCompanyAdmins(COMPANY_ID)).thenReturn(List.of(admin));
        AccountRoleChangeResponse response = service.changeRole(principal, TARGET_ID, AccountRole.HEALTH_MANAGER);

        assertThat(response).isEqualTo(new AccountRoleChangeResponse(TARGET_ID, 22L, AccountRole.HEALTH_MANAGER));
        verify(target).changeRole(AccountRole.HEALTH_MANAGER);
        verify(authSessionRepository).revokeAllByAccountId(org.mockito.ArgumentMatchers.eq(TARGET_ID),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("UT-BE-CORP-022 운영자 권한은 지정할 수 없다")
    void rejectsOperatorRole() {
        assertThatThrownBy(() -> service.changeRole(principal, TARGET_ID, AccountRole.OPERATOR))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.VALIDATION_FAILED);
        verify(accountRepository, never()).findById(ADMIN_ID);
    }

    @Test
    @DisplayName("UT-BE-CORP-023 다른 기업 계정의 권한 변경은 404로 숨긴다")
    void hidesAccountFromAnotherCompany() {
        Company anotherCompany = mock(Company.class);
        when(anotherCompany.getId()).thenReturn(99L);
        when(targetEmployee.getCompany()).thenReturn(anotherCompany);
        when(accountRepository.lockCompanyAdmins(COMPANY_ID)).thenReturn(List.of(admin));

        assertThatThrownBy(() -> service.changeRole(principal, TARGET_ID, AccountRole.HEALTH_MANAGER))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
        verify(target, never()).changeRole(org.mockito.ArgumentMatchers.any());
        verify(authSessionRepository, never()).revokeAllByAccountId(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("UT-BE-CORP-024 마지막 인사 담당자는 다른 권한으로 바꿀 수 없다")
    void protectsLastCompanyAdmin() {
        when(accountRepository.lockCompanyAdmins(COMPANY_ID)).thenReturn(List.of(admin));
        targetRole.set(AccountRole.COMPANY_ADMIN);

        assertThatThrownBy(() -> service.changeRole(principal, TARGET_ID, AccountRole.HEALTH_MANAGER))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_STATE);
        verify(target, never()).changeRole(org.mockito.ArgumentMatchers.any());
        verify(authSessionRepository, never()).revokeAllByAccountId(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }
}
