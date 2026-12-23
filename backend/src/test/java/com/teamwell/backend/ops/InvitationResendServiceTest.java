package com.teamwell.backend.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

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
import com.teamwell.backend.ops.dto.InvitationSendResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

/** API-OPS-004 초대 재발송을 DB 없이 검증한다. */
class InvitationResendServiceTest {

    private static final Long COMPANY_ID = 10L;
    private static final Long EMPLOYEE_ID = 20L;
    private static final AuthenticatedAccount OPERATOR =
            new AuthenticatedAccount(1L, 100L, AccountRole.OPERATOR);

    private final CompanyRepository companyRepository = mock(CompanyRepository.class);
    private final EmployeeRepository employeeRepository = mock(EmployeeRepository.class);
    private final AccountRepository accountRepository = mock(AccountRepository.class);
    private final CompanyInvitationRepository invitationRepository = mock(CompanyInvitationRepository.class);
    private final MailSender mailSender = mock(MailSender.class);
    private final InvitationResendService service = new InvitationResendService(
            companyRepository, employeeRepository, accountRepository, invitationRepository,
            new InvitationTokenProvider(), mailSender, mock(PlatformTransactionManager.class),
            "http://localhost:5173/invitation/accept");

    private final Company company = mock(Company.class);
    private final Employee employee = mock(Employee.class);
    private final Account operatorAccount = mock(Account.class);
    private final AtomicReference<CompanyInvitation> saved = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        when(company.getName()).thenReturn("테스트 기업");
        when(employee.getName()).thenReturn("테스트 담당자");
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.of(company));
        when(invitationRepository.findFirstAdminEmployeeId(COMPANY_ID)).thenReturn(Optional.of(EMPLOYEE_ID));
        when(employeeRepository.findByIdForUpdate(EMPLOYEE_ID)).thenReturn(Optional.of(employee));
        when(accountRepository.findById(1L)).thenReturn(Optional.of(operatorAccount));
        when(invitationRepository.save(any(CompanyInvitation.class))).thenAnswer(invocation -> {
            CompanyInvitation invitation = invocation.getArgument(0);
            ReflectionTestUtils.setField(invitation, "id", 2L);
            saved.set(invitation);
            return invitation;
        });
        when(invitationRepository.findById(2L)).thenAnswer(invocation -> Optional.of(saved.get()));
    }

    @Test
    @DisplayName("API-OPS-004 재발송하면 기존 링크를 취소하고 SENT를 저장한다")
    void resendsAndRevokesPreviousLink() {
        CompanyInvitation previous = sentInvitation(10);

        InvitationSendResponse response = service.resend(COMPANY_ID, OPERATOR);

        assertThat(response.invitationStatus()).isEqualTo("SENT");
        assertThat(previous.getRevokedAt()).isNotNull();
        assertThat(saved.get().getDeliveryStatus()).isEqualTo(CompanyInvitation.DeliveryStatus.SENT);
    }

    @Test
    @DisplayName("API-OPS-004 메일 발송에 실패하면 FAILED를 저장하고 503")
    void recordsFailure() {
        sentInvitation(10);
        doThrow(new MessageSendException("메일 발송 실패")).when(mailSender).send(any(), any(), any());

        assertError(ErrorCode.SERVICE_UNAVAILABLE);
        assertThat(saved.get().getDeliveryStatus()).isEqualTo(CompanyInvitation.DeliveryStatus.FAILED);
    }

    @Test
    @DisplayName("API-OPS-004 마지막 발송 후 3분 이내면 429")
    void rejectsDuringCooldown() {
        sentInvitation(1);

        assertError(ErrorCode.RATE_LIMITED);
        verify(mailSender, never()).send(any(), any(), any());
    }

    @Test
    @DisplayName("API-OPS-004 가입을 마친 기업은 409")
    void rejectsCompletedCompany() {
        sentInvitation(10);
        when(accountRepository.existsByEmployeeId(EMPLOYEE_ID)).thenReturn(true);

        assertError(ErrorCode.INVALID_STATE);
        verify(mailSender, never()).send(any(), any(), any());
    }

    @Test
    @DisplayName("API-OPS-004 없는 기업은 404")
    void rejectsUnknownCompany() {
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.empty());

        assertError(ErrorCode.RESOURCE_NOT_FOUND);
        verify(mailSender, never()).send(any(), any(), any());
    }

    @Test
    @DisplayName("API-OPS-004 발송 중인 요청이 있으면 또 보내지 않는다")
    void rejectsWhileAnotherRequestIsSending() {
        CompanyInvitation pending = new CompanyInvitation(
                employee, operatorAccount, "admin@example.com", new byte[32],
                LocalDateTime.now(ZoneOffset.UTC).plusMinutes(30));
        when(invitationRepository.findByEmployeeIdOrderByIdAsc(EMPLOYEE_ID)).thenReturn(List.of(pending));

        assertError(ErrorCode.RATE_LIMITED);
        verify(mailSender, never()).send(any(), any(), any());
    }

    private CompanyInvitation sentInvitation(int minutesAgo) {
        LocalDateTime sentAt = LocalDateTime.now(ZoneOffset.UTC).minusMinutes(minutesAgo);
        CompanyInvitation invitation = new CompanyInvitation(
                employee, operatorAccount, "admin@example.com", new byte[32], sentAt.plusMinutes(30));
        invitation.markSent(sentAt);
        when(invitationRepository.findByEmployeeIdOrderByIdAsc(EMPLOYEE_ID)).thenReturn(List.of(invitation));
        return invitation;
    }

    private void assertError(ErrorCode expected) {
        assertThatThrownBy(() -> service.resend(COMPANY_ID, OPERATOR))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(expected));
    }
}
