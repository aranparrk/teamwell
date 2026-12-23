
package com.teamwell.backend.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.company.Company;
import com.teamwell.backend.company.CompanyRepository;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.employee.EmployeeRepository;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import com.teamwell.backend.global.message.MailSender;
import com.teamwell.backend.global.message.MessageSendException;
import com.teamwell.backend.ops.dto.CompanyRegistrationResponse;
import com.teamwell.backend.ops.dto.CompanyValidationRequest;
import com.teamwell.backend.ops.dto.CompanyValidationResponse;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * API-OPS-005, API-OPS-006의 기업 등록 및 최초 담당자 초대 업무를 검증한다.
 * DB 연결 없이 Mockito를 사용해 Service 로직을 단위 테스트한다.
 */
class OpsCompanyServiceTest {

    private static final Long OPERATOR_ACCOUNT_ID = 1L;
    private static final Long COMPANY_ID = 10L;
    private static final Long EMPLOYEE_ID = 20L;

    private static final String INVITATION_BASE_URL =
            "http://localhost:5173/invitation/accept";

    private static final String RAW_TOKEN = "test-invitation-token";

    private static final byte[] TOKEN_HASH = new byte[32];

    private static final LocalDateTime EXPIRES_AT =
            LocalDateTime.of(2026, 12, 23, 12, 30);

    private CompanyRepository companyRepository;
    private EmployeeRepository employeeRepository;
    private AccountRepository accountRepository;
    private CompanyInvitationRepository companyInvitationRepository;
    private InvitationTokenProvider invitationTokenProvider;
    private MailSender mailSender;

    private OpsCompanyService service;

    private Account operatorAccount;
    private AuthenticatedAccount authenticatedAccount;

    @BeforeEach
    void setUp() {
        companyRepository = mock(CompanyRepository.class);
        employeeRepository = mock(EmployeeRepository.class);
        accountRepository = mock(AccountRepository.class);
        companyInvitationRepository = mock(CompanyInvitationRepository.class);
        invitationTokenProvider = mock(InvitationTokenProvider.class);
        mailSender = mock(MailSender.class);

        service = new OpsCompanyService(
                companyRepository,
                employeeRepository,
                accountRepository,
                companyInvitationRepository,
                invitationTokenProvider,
                mailSender,
                INVITATION_BASE_URL
        );

        operatorAccount = mock(Account.class);

        authenticatedAccount = new AuthenticatedAccount(
                OPERATOR_ACCOUNT_ID,
                100L,
                AccountRole.OPERATOR
        );

        when(accountRepository.findById(OPERATOR_ACCOUNT_ID))
                .thenReturn(Optional.of(operatorAccount));

        when(invitationTokenProvider.generateToken())
                .thenReturn(RAW_TOKEN);

        when(invitationTokenProvider.hashToken(RAW_TOKEN))
                .thenReturn(TOKEN_HASH);

        when(invitationTokenProvider.calculateExpiresAt(any(LocalDateTime.class)))
                .thenReturn(EXPIRES_AT);
    }

    /**
     * API-OPS-005
     * 신규 사업자등록번호는 등록 가능한 것으로 반환해야 한다.
     */
    @Test
    @DisplayName("UT-BE-OPS-005-01 신규 사업자등록번호 사전 확인")
    void validatesNewBusinessNumber() {
        CompanyValidationResponse response =
                service.validateCompany(request());

        verify(companyRepository)
                .existsByBusinessRegistrationNo("1234567890");

        assertThat(response.valid()).isTrue();
        assertThat(response.businessNumberAvailable()).isTrue();
        assertThat(response.message()).isEqualTo("등록 가능한 기업입니다.");
    }

    /**
     * API-OPS-005
     * 이미 등록된 사업자등록번호는 중복 오류로 처리해야 한다.
     */
    @Test
    @DisplayName("UT-BE-OPS-005-02 중복 사업자등록번호 사전 확인")
    void rejectsDuplicateBusinessNumberDuringValidation() {
        when(companyRepository.existsByBusinessRegistrationNo("1234567890"))
                .thenReturn(true);

        assertThatThrownBy(() -> service.validateCompany(request()))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(ErrorCode.DUPLICATE_RESOURCE)
                );

        verify(companyRepository, never())
                .saveAndFlush(any(Company.class));
    }

    /**
     * API-OPS-006
     * 기업, 최초 담당자, 초대 정보를 저장하고 메일 발송 성공 상태를 반환해야 한다.
     */
    @Test
    @DisplayName("UT-BE-OPS-006-01 기업 등록 및 초대 메일 발송 성공")
    void registersCompanyAndSendsInvitationSuccessfully() {
        prepareCompanyAndEmployeeSave();

        CompanyRegistrationResponse response =
                service.saveCompanyAndFirstAdmin(request(), authenticatedAccount);

        ArgumentCaptor<Company> companyCaptor =
                ArgumentCaptor.forClass(Company.class);

        verify(companyRepository).saveAndFlush(companyCaptor.capture());

        Company savedCompany = companyCaptor.getValue();

        assertThat(savedCompany.getName()).isEqualTo("테스트 기업");
        assertThat(savedCompany.getBusinessRegistrationNo())
                .isEqualTo("1234567890");

        // 최초 담당자 가입이 끝나기 전에는 기업코드를 발급하지 않는다.
        assertThat(savedCompany.getCompanyCode()).isNull();

        ArgumentCaptor<Employee> employeeCaptor =
                ArgumentCaptor.forClass(Employee.class);

        verify(employeeRepository).save(employeeCaptor.capture());

        Employee savedEmployee = employeeCaptor.getValue();

        assertThat(savedEmployee.getCompany()).isSameAs(savedCompany);
        assertThat(savedEmployee.getEmployeeNo()).isEqualTo("TEST001");
        assertThat(savedEmployee.getName()).isEqualTo("테스트 담당자");

        ArgumentCaptor<CompanyInvitation> invitationCaptor =
                ArgumentCaptor.forClass(CompanyInvitation.class);

        verify(companyInvitationRepository).save(invitationCaptor.capture());

        CompanyInvitation savedInvitation = invitationCaptor.getValue();

        assertThat(savedInvitation.getEmployee()).isSameAs(savedEmployee);
        assertThat(savedInvitation.getInvitedBy()).isSameAs(operatorAccount);
        assertThat(savedInvitation.getEmail()).isEqualTo("admin@example.com");
        assertThat(savedInvitation.getTokenHash()).containsExactly(TOKEN_HASH);
        assertThat(savedInvitation.getExpiresAt()).isEqualTo(EXPIRES_AT);
        assertThat(savedInvitation.getDeliveryStatus())
                .isEqualTo(CompanyInvitation.DeliveryStatus.SENT);

        ArgumentCaptor<String> mailContentCaptor =
                ArgumentCaptor.forClass(String.class);

        verify(mailSender).send(
                eq("admin@example.com"),
                eq(OpsInvitationMailTemplate.SUBJECT),
                mailContentCaptor.capture()
        );

        assertThat(mailContentCaptor.getValue())
                .contains(INVITATION_BASE_URL + "?token=" + RAW_TOKEN);

        assertThat(response.companyId()).isEqualTo(COMPANY_ID);
        assertThat(response.companyName()).isEqualTo("테스트 기업");
        assertThat(response.invitationStatus()).isEqualTo("SENT");
        assertThat(response.signupStatus()).isEqualTo("PENDING");
        assertThat(response.companyCode()).isNull();
    }

    /**
     * API-OPS-006
     * 메일 발송 실패가 기업 등록 실패로 이어지면 안 된다.
     */
    @Test
    @DisplayName("UT-BE-OPS-006-02 초대 메일 발송 실패 시 기업 등록 유지")
    void keepsCompanyWhenInvitationMailFails() {
        prepareCompanyAndEmployeeSave();

        org.mockito.Mockito.doThrow(
                new MessageSendException("메일 발송 실패")
        ).when(mailSender).send(
                eq("admin@example.com"),
                eq(OpsInvitationMailTemplate.SUBJECT),
                any(String.class)
        );

        CompanyRegistrationResponse response =
                service.saveCompanyAndFirstAdmin(request(), authenticatedAccount);

        ArgumentCaptor<CompanyInvitation> invitationCaptor =
                ArgumentCaptor.forClass(CompanyInvitation.class);

        verify(companyInvitationRepository).save(invitationCaptor.capture());

        CompanyInvitation savedInvitation = invitationCaptor.getValue();

        assertThat(savedInvitation.getDeliveryStatus())
                .isEqualTo(CompanyInvitation.DeliveryStatus.FAILED);

        // 메일 실패와 관계없이 기업 및 최초 담당자 저장은 수행되어야 한다.
        verify(companyRepository).saveAndFlush(any(Company.class));
        verify(employeeRepository).save(any(Employee.class));

        assertThat(response.companyId()).isEqualTo(COMPANY_ID);
        assertThat(response.invitationStatus()).isEqualTo("FAILED");
        assertThat(response.signupStatus()).isEqualTo("PENDING");
        assertThat(response.companyCode()).isNull();
    }

    /**
     * API-OPS-006
     * 중복 사업자등록번호가 확인되면 기업과 담당자를 저장하지 않아야 한다.
     */
    @Test
    @DisplayName("UT-BE-OPS-006-03 중복 사업자등록번호 기업 등록 차단")
    void doesNotRegisterDuplicateCompany() {
        when(companyRepository.existsByBusinessRegistrationNo("1234567890"))
                .thenReturn(true);

        assertThatThrownBy(
                () -> service.saveCompanyAndFirstAdmin(request(), authenticatedAccount)
        ).isInstanceOfSatisfying(
                BusinessException.class,
                exception -> assertThat(exception.getErrorCode())
                        .isEqualTo(ErrorCode.DUPLICATE_RESOURCE)
        );

        verify(companyRepository, never())
                .saveAndFlush(any(Company.class));

        verify(employeeRepository, never())
                .save(any(Employee.class));

        verify(companyInvitationRepository, never())
                .save(any(CompanyInvitation.class));

        verify(mailSender, never())
                .send(any(String.class), any(String.class), any(String.class));
    }

    /**
     * API-OPS-006
     * 사전 중복 검사 이후 DB UNIQUE 제약조건 위반이 발생해도 중복 오류로 변환해야 한다.
     */
    @Test
    @DisplayName("UT-BE-OPS-006-04 사업자등록번호 DB 제약조건 위반 처리")
    void translatesBusinessNumberConstraintViolation() {
        ConstraintViolationException violation =
                mock(ConstraintViolationException.class);

        when(violation.getConstraintName())
                .thenReturn("uq_companies_business_no");

        when(companyRepository.saveAndFlush(any(Company.class)))
                .thenThrow(
                        new DataIntegrityViolationException(
                                "사업자등록번호 중복",
                                violation
                        )
                );

        assertThatThrownBy(
                () -> service.saveCompanyAndFirstAdmin(request(), authenticatedAccount)
        ).isInstanceOfSatisfying(
                BusinessException.class,
                exception -> assertThat(exception.getErrorCode())
                        .isEqualTo(ErrorCode.DUPLICATE_RESOURCE)
        );

        verify(employeeRepository, never())
                .save(any(Employee.class));
    }

    /**
     * API-OPS-006
     * 사업자등록번호 중복이 아닌 DB 오류는 임의로 중복 오류로 변환하지 않아야 한다.
     */
    @Test
    @DisplayName("UT-BE-OPS-006-05 일반 DB 저장 오류 전달")
    void propagatesOtherStorageErrors() {
        DataIntegrityViolationException storageError =
                new DataIntegrityViolationException("일반 DB 저장 오류");

        when(companyRepository.saveAndFlush(any(Company.class)))
                .thenThrow(storageError);

        assertThatThrownBy(
                () -> service.saveCompanyAndFirstAdmin(request(), authenticatedAccount)
        ).isSameAs(storageError);

        verify(employeeRepository, never())
                .save(any(Employee.class));
    }

    /**
     * 기업과 최초 담당자 저장 성공 상황을 공통으로 준비한다.
     */
    private void prepareCompanyAndEmployeeSave() {
        when(companyRepository.saveAndFlush(any(Company.class)))
                .thenAnswer(invocation -> {
                    Company company = invocation.getArgument(0);
                    ReflectionTestUtils.setField(company, "id", COMPANY_ID);
                    return company;
                });

        when(employeeRepository.save(any(Employee.class)))
                .thenAnswer(invocation -> {
                    Employee employee = invocation.getArgument(0);
                    ReflectionTestUtils.setField(employee, "id", EMPLOYEE_ID);
                    return employee;
                });
    }

    /**
     * API 요청에 사용하는 테스트 데이터.
     */
    private CompanyValidationRequest request() {
        return new CompanyValidationRequest(
                "테스트 기업",
                "123-45-67890",
                "테스트 담당자",
                "admin@example.com",
                "TEST001"
        );
    }
}
