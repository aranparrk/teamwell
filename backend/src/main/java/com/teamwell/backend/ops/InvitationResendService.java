package com.teamwell.backend.ops;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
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

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 가입 초대 메일 재발송(API-OPS-004).
 * 메일 발송은 트랜잭션 밖에서 한다: 준비(저장) → 발송 → 결과 저장.
 */
@Service
public class InvitationResendService {

    private static final Logger log = LoggerFactory.getLogger(InvitationResendService.class);

    private final CompanyRepository companyRepository;
    private final EmployeeRepository employeeRepository;
    private final AccountRepository accountRepository;
    private final CompanyInvitationRepository invitationRepository;
    private final InvitationTokenProvider tokenProvider;
    private final MailSender mailSender;
    private final TransactionTemplate transaction;
    private final String invitationBaseUrl;

    public InvitationResendService(
            CompanyRepository companyRepository,
            EmployeeRepository employeeRepository,
            AccountRepository accountRepository,
            CompanyInvitationRepository invitationRepository,
            InvitationTokenProvider tokenProvider,
            MailSender mailSender,
            PlatformTransactionManager transactionManager,
            @Value("${teamwell.invitation.base-url}") String invitationBaseUrl
    ) {
        this.companyRepository = companyRepository;
        this.employeeRepository = employeeRepository;
        this.accountRepository = accountRepository;
        this.invitationRepository = invitationRepository;
        this.tokenProvider = tokenProvider;
        this.mailSender = mailSender;
        this.invitationBaseUrl = invitationBaseUrl;
        this.transaction = new TransactionTemplate(transactionManager);
        // 잠금을 얻은 뒤에는 앞 요청이 저장한 행이 보여야 한다(MySQL 기본 REPEATABLE READ는 안 보일 수 있다).
        this.transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public InvitationSendResponse resend(Long companyId, AuthenticatedAccount operator) {
        Prepared prepared = Objects.requireNonNull(
                transaction.execute(status -> prepare(companyId, operator)));

        try {
            mailSender.send(prepared.email(), prepared.subject(), prepared.content());
        } catch (MessageSendException ex) {
            // 실패 기록을 먼저 커밋한 뒤 예외를 던져야 기록이 롤백되지 않는다.
            transaction.executeWithoutResult(status ->
                    find(prepared.invitationId()).markFailed());
            log.warn("초대 메일 발송 실패: invitationId={}", prepared.invitationId(), ex);
            throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE,
                    "초대 메일을 보내지 못했습니다. 잠시 후 다시 시도해 주세요.");
        }

        LocalDateTime sentAt = now();
        transaction.executeWithoutResult(status ->
                find(prepared.invitationId()).markSent(sentAt));

        return new InvitationSendResponse(companyId,
                find(prepared.invitationId()).invitationStatusAt(sentAt), sentAt.toInstant(ZoneOffset.UTC));
    }

    private Prepared prepare(Long companyId, AuthenticatedAccount operator) {
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        Long employeeId = invitationRepository.findFirstAdminEmployeeId(companyId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_STATE,
                        "최초 담당자 초대 정보가 없습니다."));
        // 같은 담당자에 대한 동시 요청(중복 클릭)은 여기서 한 줄로 선다.
        Employee employee = employeeRepository.findByIdForUpdate(employeeId).orElseThrow();

        if (company.getCompanyCode() != null || accountRepository.existsByEmployeeId(employeeId)) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "이미 가입을 완료한 기업입니다.");
        }

        List<CompanyInvitation> history = invitationRepository.findByEmployeeIdOrderByIdAsc(employeeId);
        CompanyInvitation latest = history.getLast();
        LocalDateTime now = now();

        // 발급 시각 = 만료 시각 - 30분. 발송 중(PENDING)인 요청이 있으면 또 보내지 않는다.
        if (latest.getDeliveryStatus() == CompanyInvitation.DeliveryStatus.PENDING
                && latest.getRevokedAt() == null
                && latest.getExpiresAt().isAfter(
                        tokenProvider.calculateExpiresAt(now.minus(InvitationResendPolicy.COOLDOWN)))) {
            throw new BusinessException(ErrorCode.RATE_LIMITED,
                    "초대 메일을 발송하는 중입니다. 잠시 후 다시 확인해 주세요.");
        }

        InvitationResendPolicy.check(history.stream()
                .filter(i -> i.getDeliveryStatus() == CompanyInvitation.DeliveryStatus.SENT)
                .map(CompanyInvitation::getSentAt)
                .sorted()
                .toList(), now);

        history.stream()
                .filter(i -> i.getUsedAt() == null && i.getRevokedAt() == null)
                .forEach(i -> i.revoke(now));

        Account operatorAccount = accountRepository.findById(operator.accountId())
                .orElseThrow(() -> new IllegalStateException("인증된 운영자 계정을 찾을 수 없습니다."));
        String rawToken = tokenProvider.generateToken();
        LocalDateTime expiresAt = tokenProvider.calculateExpiresAt(now);
        CompanyInvitation invitation = invitationRepository.save(new CompanyInvitation(
                employee, operatorAccount, latest.getEmail(), tokenProvider.hashToken(rawToken), expiresAt));

        String content = OpsInvitationMailTemplate.content(
                employee.getName(),
                company.getName(),
                invitationBaseUrl + "?token=" + rawToken,
                OpsInvitationMailTemplate.formatExpiresAt(expiresAt));

        return new Prepared(invitation.getId(), invitation.getEmail(),
                OpsInvitationMailTemplate.subject(company.getName()), content);
    }

    private CompanyInvitation find(Long invitationId) {
        return invitationRepository.findById(invitationId).orElseThrow();
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
    }

    private record Prepared(Long invitationId, String email, String subject, String content) {
    }
}
