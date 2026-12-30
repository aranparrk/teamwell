package com.teamwell.backend.employee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.account.AuthSessionRepository;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.company.Company;
import com.teamwell.backend.followup.FollowUpCase;
import com.teamwell.backend.followup.FollowUpCaseRepository;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EmployeeOffboardingServiceTest {

    private static final Long ACTOR_ID = 100L;
    private static final Long EMPLOYEE_ID = 200L;
    private static final Long COMPANY_ID = 300L;
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Seoul");

    private AccountRepository accountRepository;
    private EmployeeRepository employeeRepository;
    private EmployeeAffiliationHistoryRepository affiliationHistoryRepository;
    private AuthSessionRepository authSessionRepository;
    private FollowUpCaseRepository followUpCaseRepository;
    private EmployeeOffboardingService service;
    private AuthenticatedAccount principal;
    private Account actor;
    private Employee employee;
    private Account target;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        employeeRepository = mock(EmployeeRepository.class);
        affiliationHistoryRepository = mock(EmployeeAffiliationHistoryRepository.class);
        authSessionRepository = mock(AuthSessionRepository.class);
        followUpCaseRepository = mock(FollowUpCaseRepository.class);
        service = new EmployeeOffboardingService(accountRepository, employeeRepository,
                affiliationHistoryRepository, authSessionRepository, followUpCaseRepository);
        principal = new AuthenticatedAccount(ACTOR_ID, 1L, AccountRole.COMPANY_ADMIN);

        Company company = mock(Company.class);
        when(company.getId()).thenReturn(COMPANY_ID);
        Employee actorEmployee = mock(Employee.class);
        when(actorEmployee.getCompany()).thenReturn(company);
        when(actorEmployee.isActive()).thenReturn(true);
        actor = mock(Account.class);
        when(actor.getRole()).thenReturn(AccountRole.COMPANY_ADMIN);
        when(actor.getEmployee()).thenReturn(actorEmployee);
        when(accountRepository.findById(ACTOR_ID)).thenReturn(Optional.of(actor));
        when(accountRepository.lockCompanyAdmins(COMPANY_ID)).thenReturn(List.of(actor));

        employee = mock(Employee.class);
        when(employee.getId()).thenReturn(EMPLOYEE_ID);
        when(employee.isActive()).thenReturn(true);
        when(employeeRepository.findByIdAndCompanyIdForUpdate(EMPLOYEE_ID, COMPANY_ID))
                .thenReturn(Optional.of(employee));
        target = mock(Account.class);
        when(target.getId()).thenReturn(400L);
        when(target.getRole()).thenReturn(AccountRole.EMPLOYEE);
        when(accountRepository.findByEmployeeIdForUpdate(EMPLOYEE_ID)).thenReturn(Optional.of(target));
        when(affiliationHistoryRepository.saveAndFlush(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(followUpCaseRepository.findPendingOrInProgressByEmployeeIdForUpdate(EMPLOYEE_ID))
                .thenReturn(List.of());
    }

    @Test
    @DisplayName("UT-BE-CORP-080 퇴사 처리는 소속 이력, 계정 연결, 세션, 모든 미종결 사후관리를 정리한다")
    void resignCompletesAllOffboardingSteps() {
        FollowUpCase pendingCase = mock(FollowUpCase.class);
        FollowUpCase activeCase = mock(FollowUpCase.class);
        when(followUpCaseRepository.findPendingOrInProgressByEmployeeIdForUpdate(EMPLOYEE_ID))
                .thenReturn(List.of(pendingCase, activeCase));

        EmployeeOffboardingResponse response = service.resign(principal, EMPLOYEE_ID,
                new EmployeeOffboardingRequest(LocalDate.now(BUSINESS_ZONE)));

        assertThat(response.employeeId()).isEqualTo(EMPLOYEE_ID);
        assertThat(response.offboardingDate()).isEqualTo(LocalDate.now(BUSINESS_ZONE));
        assertThat(response.accountId()).isEqualTo(400L);
        assertThat(response.accountRole()).isEqualTo(AccountRole.EMPLOYEE);
        assertThat(response.closedFollowUpCaseCount()).isEqualTo(2);
        assertThat(response.endedAt()).isNotNull();
        LocalDateTime endedAt = LocalDateTime.ofInstant(response.endedAt(), ZoneOffset.UTC);
        var order = inOrder(employee, employeeRepository, affiliationHistoryRepository, target,
                authSessionRepository, pendingCase, activeCase);
        order.verify(employee).resign(endedAt);
        order.verify(employeeRepository).flush();
        order.verify(affiliationHistoryRepository).saveAndFlush(org.mockito.ArgumentMatchers.any());
        order.verify(target).endEmployment();
        order.verify(authSessionRepository).revokeAllByAccountId(400L, endedAt);
        order.verify(pendingCase).closeForResignation(endedAt);
        order.verify(activeCase).closeForResignation(endedAt);
    }

    @Test
    @DisplayName("UT-BE-CORP-081 미래 퇴사일은 400으로 거절하고 저장하지 않는다")
    void rejectsFutureOffboardingDate() {
        assertThatThrownBy(() -> service.resign(principal, EMPLOYEE_ID,
                new EmployeeOffboardingRequest(LocalDate.now(BUSINESS_ZONE).plusDays(1))))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.VALIDATION_FAILED);

        verify(accountRepository, never()).findById(ACTOR_ID);
        verify(employeeRepository, never()).findByIdAndCompanyIdForUpdate(EMPLOYEE_ID, COMPANY_ID);
    }

    @Test
    @DisplayName("UT-BE-CORP-082 마지막 기업 인사 담당자는 퇴사 처리할 수 없다")
    void rejectsLastCompanyAdmin() {
        when(accountRepository.findByEmployeeIdForUpdate(EMPLOYEE_ID)).thenReturn(Optional.of(actor));

        assertThatThrownBy(() -> service.resign(principal, EMPLOYEE_ID,
                new EmployeeOffboardingRequest(LocalDate.now(BUSINESS_ZONE))))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_STATE);

        verify(employee, never()).resign(org.mockito.ArgumentMatchers.any());
        verify(affiliationHistoryRepository, never()).saveAndFlush(org.mockito.ArgumentMatchers.any());
        verify(authSessionRepository, never()).revokeAllByAccountId(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }
}
