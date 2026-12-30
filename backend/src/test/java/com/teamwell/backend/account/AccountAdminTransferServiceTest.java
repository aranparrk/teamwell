package com.teamwell.backend.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.company.Company;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;

class AccountAdminTransferServiceTest {

    private static final Long COMPANY_ID = 7L;
    private static final Long ADMIN_ID = 11L;
    private static final Long SUCCESSOR_ID = 12L;

    private final AccountRepository accountRepository = mock(AccountRepository.class);
    private final AuthSessionRepository authSessionRepository = mock(AuthSessionRepository.class);
    private final AccountRoleService service = new AccountRoleService(accountRepository, authSessionRepository);
    private final AuthenticatedAccount principal =
            new AuthenticatedAccount(ADMIN_ID, 101L, AccountRole.COMPANY_ADMIN);

    private Account admin;
    private Account successor;
    private Employee adminEmployee;
    private Employee successorEmployee;
    private Company company;
    private final AtomicReference<AccountRole> successorRole = new AtomicReference<>();
    private final AtomicReference<AccountRole> adminRole = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        admin = mock(Account.class);
        successor = mock(Account.class);
        adminEmployee = mock(Employee.class);
        successorEmployee = mock(Employee.class);
        company = mock(Company.class);

        when(accountRepository.findById(ADMIN_ID)).thenReturn(Optional.of(admin));
        when(admin.getId()).thenReturn(ADMIN_ID);
        adminRole.set(AccountRole.COMPANY_ADMIN);
        when(admin.getRole()).thenAnswer(invocation -> adminRole.get());
        doAnswer(invocation -> {
            adminRole.set(invocation.getArgument(0));
            return null;
        }).when(admin).changeRole(org.mockito.ArgumentMatchers.any());
        when(admin.getEmployee()).thenReturn(adminEmployee);
        when(adminEmployee.isActive()).thenReturn(true);
        when(adminEmployee.getCompany()).thenReturn(company);
        when(company.getId()).thenReturn(COMPANY_ID);

        when(accountRepository.lockActiveCompanyAdmins(COMPANY_ID)).thenReturn(List.of(admin));
        when(accountRepository.findByIdForRoleChange(SUCCESSOR_ID)).thenReturn(Optional.of(successor));
        when(successor.getId()).thenReturn(SUCCESSOR_ID);
        successorRole.set(AccountRole.EMPLOYEE);
        when(successor.getRole()).thenAnswer(invocation -> successorRole.get());
        doAnswer(invocation -> {
            successorRole.set(invocation.getArgument(0));
            return null;
        }).when(successor).changeRole(org.mockito.ArgumentMatchers.any());
        when(successor.getEmployee()).thenReturn(successorEmployee);
        when(successorEmployee.isActive()).thenReturn(true);
        when(successorEmployee.getCompany()).thenReturn(company);
    }

    @Test
    @DisplayName("UT-BE-CORP-088 마지막 인사 담당자는 일반 임직원에게 권한을 넘기고 양쪽 세션을 폐기한다")
    void transfersRoleAndRevokesBothSessions() {
        AccountAdminTransferResponse response = service.transferCompanyAdmin(principal, SUCCESSOR_ID);

        assertThat(response.successorAccountId()).isEqualTo(SUCCESSOR_ID);
        assertThat(response.successorRole()).isEqualTo(AccountRole.COMPANY_ADMIN);
        assertThat(response.previousAdminAccountId()).isEqualTo(ADMIN_ID);
        assertThat(response.previousAdminRole()).isEqualTo(AccountRole.EMPLOYEE);
        assertThat(response.transferredAt())
                .isBetween(Instant.now().minusSeconds(5), Instant.now().plusSeconds(5));
        verify(successor).changeRole(AccountRole.COMPANY_ADMIN);
        verify(admin).changeRole(AccountRole.EMPLOYEE);
        verify(authSessionRepository).revokeAllByAccountId(org.mockito.ArgumentMatchers.eq(SUCCESSOR_ID),
                org.mockito.ArgumentMatchers.any());
        verify(authSessionRepository).revokeAllByAccountId(org.mockito.ArgumentMatchers.eq(ADMIN_ID),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("UT-BE-CORP-089 보건 담당자는 인사 담당자 후임으로 지정할 수 없다")
    void rejectsHealthManagerSuccessor() {
        successorRole.set(AccountRole.HEALTH_MANAGER);

        assertThatThrownBy(() -> service.transferCompanyAdmin(principal, SUCCESSOR_ID))
                .isInstanceOf(BusinessException.class)
                .satisfies(exception -> {
                    BusinessException businessException = (BusinessException) exception;
                    assertThat(businessException.getErrorCode()).isEqualTo(ErrorCode.INVALID_STATE);
                    assertThat(businessException.getMessage()).isEqualTo("보건 담당자는 후임자로 지정할 수 없어요");
                });
        verify(successor, never()).changeRole(org.mockito.ArgumentMatchers.any());
        verify(admin, never()).changeRole(org.mockito.ArgumentMatchers.any());
        verify(authSessionRepository, never()).revokeAllByAccountId(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("UT-BE-CORP-090 퇴사한 임직원은 인사 담당자 후임으로 지정할 수 없다")
    void rejectsResignedSuccessor() {
        when(successorEmployee.isActive()).thenReturn(false);

        assertInvalidSuccessor();
    }

    @Test
    @DisplayName("UT-BE-CORP-091 비활성 계정은 인사 담당자 후임으로 지정할 수 없다")
    void rejectsDisabledSuccessor() {
        when(successor.getDisabledAt()).thenReturn(LocalDateTime.now());

        assertInvalidSuccessor();
    }

    @Test
    @DisplayName("UT-BE-CORP-092 다른 기업 계정은 후임 인사 담당자로 찾을 수 없게 한다")
    void hidesSuccessorFromAnotherCompany() {
        Company anotherCompany = mock(Company.class);
        when(anotherCompany.getId()).thenReturn(99L);
        when(successorEmployee.getCompany()).thenReturn(anotherCompany);

        assertThatThrownBy(() -> service.transferCompanyAdmin(principal, SUCCESSOR_ID))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
        verify(successor, never()).changeRole(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("UT-BE-CORP-093 인사 담당자가 둘 이상이면 마지막 담당자 권한 이관을 거절한다")
    void rejectsTransferWhileAnotherAdminExists() {
        when(accountRepository.lockActiveCompanyAdmins(COMPANY_ID)).thenReturn(List.of(admin, mock(Account.class)));

        assertThatThrownBy(() -> service.transferCompanyAdmin(principal, SUCCESSOR_ID))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_STATE);
        verify(successor, never()).changeRole(org.mockito.ArgumentMatchers.any());
        verify(admin, never()).changeRole(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("UT-BE-CORP-095 본인 계정 ID를 후임자로 보내면 400 VALIDATION_FAILED로 거절한다")
    void rejectsSelfAsSuccessor() {
        assertThatThrownBy(() -> service.transferCompanyAdmin(principal, ADMIN_ID))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.VALIDATION_FAILED);
        verify(accountRepository, never()).lockActiveCompanyAdmins(org.mockito.ArgumentMatchers.any());
        verify(successor, never()).changeRole(org.mockito.ArgumentMatchers.any());
        verify(admin, never()).changeRole(org.mockito.ArgumentMatchers.any());
        verify(authSessionRepository, never()).revokeAllByAccountId(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    private void assertInvalidSuccessor() {
        assertThatThrownBy(() -> service.transferCompanyAdmin(principal, SUCCESSOR_ID))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_STATE);
        verify(successor, never()).changeRole(org.mockito.ArgumentMatchers.any());
        verify(admin, never()).changeRole(org.mockito.ArgumentMatchers.any());
        verify(authSessionRepository, never()).revokeAllByAccountId(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }
}
