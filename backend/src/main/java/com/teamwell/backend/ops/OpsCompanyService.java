package com.teamwell.backend.ops;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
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
import com.teamwell.backend.ops.dto.CompanyRegistrationResponse;
import com.teamwell.backend.ops.dto.CompanyValidationRequest;
import com.teamwell.backend.ops.dto.CompanyValidationResponse;

import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
public class OpsCompanyService {

    private final CompanyRepository companyRepository;
    private final EmployeeRepository employeeRepository;
    private final AccountRepository accountRepository;
    private final CompanyInvitationRepository companyInvitationRepository;
    private final InvitationTokenProvider invitationTokenProvider;
    private final MailSender mailSender;
    private final TransactionTemplate transaction;
    private final String invitationBaseUrl;

    public OpsCompanyService(
            CompanyRepository companyRepository,
            EmployeeRepository employeeRepository,
            AccountRepository accountRepository,
            CompanyInvitationRepository companyInvitationRepository,
            InvitationTokenProvider invitationTokenProvider,
            MailSender mailSender,
            PlatformTransactionManager transactionManager,
            @Value("${teamwell.invitation.base-url}") String invitationBaseUrl
    ) {
        this.companyRepository = companyRepository;
        this.employeeRepository = employeeRepository;
        this.accountRepository = accountRepository;
        this.companyInvitationRepository = companyInvitationRepository;
        this.invitationTokenProvider = invitationTokenProvider;
        this.mailSender = mailSender;
        this.transaction = new TransactionTemplate(transactionManager);
        this.invitationBaseUrl = invitationBaseUrl;
    }

    // 검증된 입력의 사업자등록번호만 기업 중복 기준으로 확인한다.
    @Transactional(readOnly = true)
    public CompanyValidationResponse validateCompany(CompanyValidationRequest request) {
        String businessNumber = normalizeBusinessNumber(request.businessNumber());

        if (companyRepository.existsByBusinessRegistrationNo(businessNumber)) {
            throw new BusinessException(
                    ErrorCode.DUPLICATE_RESOURCE,
                    "이미 등록된 사업자등록번호입니다."
            );
        }

        return new CompanyValidationResponse(true, true, "등록 가능한 기업입니다.");
    }

    /**
     * 기업과 최초 담당자 임시 명부를 저장하고 초대 메일을 발송한다.
     * 메일 발송은 트랜잭션 밖에서 한다: 저장(커밋) → 발송 → 결과 저장.
     *
     * <p>메일 발송 실패는 기업 등록 실패로 처리하지 않는다.
     *
     * @throws BusinessException 409 DUPLICATE_RESOURCE: 이미 등록된 사업자등록번호
     */
    public CompanyRegistrationResponse saveCompanyAndFirstAdmin(
            CompanyValidationRequest request,
            AuthenticatedAccount authenticatedAccount
    ) {
        // 커밋 전에 메일을 보내면, 저장이 실패했을 때 쓸 수 없는 링크가 전달된다.
        Prepared prepared = Objects.requireNonNull(
                transaction.execute(status -> prepare(request, authenticatedAccount)));

        boolean sent = true;
        try {
            mailSender.send(prepared.email(),
                    OpsInvitationMailTemplate.subject(prepared.companyName()), prepared.content());
        } catch (MessageSendException ex) {
            // 메일 발송 실패 원인을 추적할 수 있도록 기록한다.
            log.warn("최초 인사 담당자 초대 메일 발송에 실패했습니다. companyId={}", prepared.companyId(), ex);
            sent = false;
        }

        return new CompanyRegistrationResponse(
                prepared.companyId(),
                prepared.companyName(),
                recordDelivery(prepared.invitationId(), sent),
                "PENDING",
                null
        );
    }

    private Prepared prepare(
            CompanyValidationRequest request,
            AuthenticatedAccount authenticatedAccount
    ) {
        validateCompany(request);

        Account operatorAccount = accountRepository.findById(authenticatedAccount.accountId())
                .orElseThrow(() -> new IllegalStateException("인증된 운영자 계정을 찾을 수 없습니다."));

        String businessNumber = normalizeBusinessNumber(request.businessNumber());

        Company company;
        try {
            company = companyRepository.saveAndFlush(
                    new Company(request.companyName(), businessNumber)
            );
        } catch (DataIntegrityViolationException ex) {
            if (isDuplicateBusinessNumber(ex)) {
                throw new BusinessException(
                        ErrorCode.DUPLICATE_RESOURCE,
                        "이미 등록된 사업자등록번호입니다."
                );
            }
            throw ex;
        }

        Employee employee = employeeRepository.save(
                new Employee(
                        company,
                        request.firstAdminEmployeeNo(),
                        request.firstAdminName()
                )
        );

        String invitationEmail = request.firstAdminEmail()
                .trim()
                .toLowerCase(Locale.ROOT);

        LocalDateTime expiresAt = invitationTokenProvider.calculateExpiresAt(now());
        String rawToken = invitationTokenProvider.generateToken();

        CompanyInvitation invitation = companyInvitationRepository.save(new CompanyInvitation(
                employee,
                operatorAccount,
                invitationEmail,
                invitationTokenProvider.hashToken(rawToken),
                expiresAt
        ));

        String content = OpsInvitationMailTemplate.content(
                request.firstAdminName(),
                request.companyName(),
                invitationBaseUrl + "?token=" + rawToken,
                OpsInvitationMailTemplate.formatExpiresAt(expiresAt)
        );

        return new Prepared(
                company.getId(), company.getName(), invitation.getId(), invitationEmail, content);
    }

    // 발송 결과를 별도 트랜잭션에 저장하고 API에 보여 줄 초대 상태를 돌려준다.
    private String recordDelivery(Long invitationId, boolean sent) {
        return transaction.execute(status -> {
            CompanyInvitation invitation =
                    companyInvitationRepository.findById(invitationId).orElseThrow();
            LocalDateTime now = now();
            if (sent) {
                invitation.markSent(now);
            } else {
                invitation.markFailed();
            }
            return invitation.invitationStatusAt(now);
        });
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
    }

    private String normalizeBusinessNumber(String businessNumber) {
        return businessNumber.replace("-", "");
    }

    private boolean isDuplicateBusinessNumber(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                String name = violation.getConstraintName();
                return name != null && (
                        name.equals("uq_companies_business_no")
                                || name.endsWith(".uq_companies_business_no")
                );
            }
        }
        return false;
    }

    private record Prepared(
            Long companyId, String companyName, Long invitationId, String email, String content) {
    }
}
