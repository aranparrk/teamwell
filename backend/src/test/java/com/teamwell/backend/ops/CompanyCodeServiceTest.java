package com.teamwell.backend.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.company.Company;
import com.teamwell.backend.company.CompanyRepository;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** API-OPS-011 기업코드 발급을 DB 없이 검증한다. */
class CompanyCodeServiceTest {

    private static final Long COMPANY_ID = 10L;
    private static final Long ACCOUNT_ID = 30L;
    private static final Long EMPLOYEE_ID = 20L;
    private static final LocalDateTime COMPLETED_AT = LocalDateTime.of(2026, 12, 23, 3, 0);

    private final CompanyRepository companyRepository = mock(CompanyRepository.class);
    private final AccountRepository accountRepository = mock(AccountRepository.class);
    private final CompanyInvitationRepository invitationRepository = mock(CompanyInvitationRepository.class);
    private final CompanyCodeGenerator codeGenerator = mock(CompanyCodeGenerator.class);
    private final CompanyCodeService service = new CompanyCodeService(
            companyRepository, accountRepository, invitationRepository, codeGenerator, mock(EntityManager.class));

    private final Company company = mock(Company.class);
    private final Account account = mock(Account.class);
    private final CompanyInvitation invitation = mock(CompanyInvitation.class);

    @BeforeEach
    void setUp() {
        Employee employee = mock(Employee.class);
        when(company.getId()).thenReturn(COMPANY_ID);
        when(employee.getId()).thenReturn(EMPLOYEE_ID);
        when(employee.getCompany()).thenReturn(company);
        when(account.getRole()).thenReturn(AccountRole.COMPANY_ADMIN);
        when(account.getEmployee()).thenReturn(employee);
        when(invitation.getUsedAt()).thenReturn(COMPLETED_AT);

        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.of(company));
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(invitationRepository.findFirstAdminEmployeeId(COMPANY_ID)).thenReturn(Optional.of(EMPLOYEE_ID));
        when(invitationRepository.findByEmployeeIdOrderByIdAsc(EMPLOYEE_ID)).thenReturn(List.of(invitation));
    }

    @Test
    @DisplayName("UT-BE-OPS-036 기업코드 중복 시 재시도")
    void retriesWhenCodeIsTaken() {
        when(codeGenerator.generate()).thenReturn("TW-11AA-11AA", "TW-22BB-22BB");
        when(companyRepository.assignCompanyCode(COMPANY_ID, "TW-22BB-22BB")).thenReturn(1);

        CompanyCodeIssueResult result = service.issueCompanyCode(COMPANY_ID, ACCOUNT_ID, COMPLETED_AT);

        assertThat(result.companyCode()).isEqualTo("TW-22BB-22BB");
        verify(codeGenerator, times(2)).generate();
    }

    @Test
    @DisplayName("UT-BE-OPS-037 이미 발급된 기업코드 조회")
    void returnsExistingCode() {
        when(company.getCompanyCode()).thenReturn("TW-11AA-11AA");

        CompanyCodeIssueResult result = service.issueCompanyCode(COMPANY_ID, ACCOUNT_ID, COMPLETED_AT);

        assertThat(result.companyCode()).isEqualTo("TW-11AA-11AA");
        verify(codeGenerator, never()).generate();
    }

    @Test
    @DisplayName("UT-BE-OPS-038 초대를 사용하지 않은 경우")
    void rejectsWhenInvitationNotUsed() {
        when(invitation.getUsedAt()).thenReturn(null);

        assertError(ErrorCode.INVALID_STATE);
        verify(companyRepository, never()).assignCompanyCode(any(), any());
    }

    @Test
    @DisplayName("UT-BE-OPS-039 인사 담당자가 아닌 계정")
    void rejectsNonAdminAccount() {
        when(account.getRole()).thenReturn(AccountRole.EMPLOYEE);

        assertError(ErrorCode.INVALID_STATE);
    }

    @Test
    @DisplayName("UT-BE-OPS-040 존재하지 않는 기업")
    void rejectsUnknownCompany() {
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.empty());

        assertError(ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    @DisplayName("UT-BE-OPS-041 기업코드 형식 검증")
    void generatesExpectedFormat() {
        assertThat(new CompanyCodeGenerator().generate())
                .matches("^TW-[0-9]{2}[A-Z]{2}-[0-9]{2}[A-Z]{2}$");
    }

    private void assertError(ErrorCode expected) {
        assertThatThrownBy(() -> service.issueCompanyCode(COMPANY_ID, ACCOUNT_ID, COMPLETED_AT))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(expected));
    }
}
