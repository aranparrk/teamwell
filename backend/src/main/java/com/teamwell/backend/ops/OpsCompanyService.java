package com.teamwell.backend.ops;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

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
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class OpsCompanyService {

    private final CompanyRepository companyRepository;
    private final EmployeeRepository employeeRepository;
    private final AccountRepository accountRepository;
    private final CompanyInvitationRepository companyInvitationRepository;
    private final InvitationTokenProvider invitationTokenProvider;
    private final MailSender mailSender;
    private final String invitationBaseUrl;

    public OpsCompanyService(
            CompanyRepository companyRepository,
            EmployeeRepository employeeRepository,
            AccountRepository accountRepository,
            CompanyInvitationRepository companyInvitationRepository,
            InvitationTokenProvider invitationTokenProvider,
            MailSender mailSender,
            @Value("${teamwell.invitation.base-url}") String invitationBaseUrl
    ) {
        this.companyRepository = companyRepository;
        this.employeeRepository = employeeRepository;
        this.accountRepository = accountRepository;
        this.companyInvitationRepository = companyInvitationRepository;
        this.invitationTokenProvider = invitationTokenProvider;
        this.mailSender = mailSender;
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
     *
     * 메일 발송 실패는 기업 등록 실패로 처리하지 않는다.
     */
    @Transactional
    public CompanyRegistrationResponse saveCompanyAndFirstAdmin(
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

        LocalDateTime issuedAt = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
        LocalDateTime expiresAt = invitationTokenProvider.calculateExpiresAt(issuedAt);

        String rawToken = invitationTokenProvider.generateToken();
        byte[] tokenHash = invitationTokenProvider.hashToken(rawToken);

        CompanyInvitation invitation = new CompanyInvitation(
                employee,
                operatorAccount,
                invitationEmail,
                tokenHash,
                expiresAt
        );

        companyInvitationRepository.save(invitation);

        String invitationLink = invitationBaseUrl + "?token=" + rawToken;
        String expirationText = OpsInvitationMailTemplate.formatExpiresAt(expiresAt);

        String invitationStatus;

        try {
            mailSender.send(
                    invitationEmail,
                    OpsInvitationMailTemplate.SUBJECT,
                    OpsInvitationMailTemplate.content(
                            request.firstAdminName(),
                            request.companyName(),
                            invitationLink,
                            expirationText
                    )
            );

            invitation.markSent(LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS));
            invitationStatus = CompanyInvitation.DeliveryStatus.SENT.name();
        } catch (MessageSendException ex) {
            // 메일 발송 실패 원인을 추적할 수 있도록 기록한다.
            log.warn("최초 인사 담당자 초대 메일 발송에 실패했습니다. companyId={}", company.getId(), ex);

            invitation.markFailed();
            invitationStatus = CompanyInvitation.DeliveryStatus.FAILED.name();
        }

        return new CompanyRegistrationResponse(
                company.getId(),
                company.getName(),
                invitationStatus,
                "PENDING",
                null
        );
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
}