package com.teamwell.backend.employee;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.account.AuthSessionRepository;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.followup.FollowUpCase;
import com.teamwell.backend.followup.FollowUpCaseRepository;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;

/** 기업 인사 담당자의 임직원 퇴사 처리. */
@Service
public class EmployeeOffboardingService {

    private static final Logger log = LoggerFactory.getLogger(EmployeeOffboardingService.class);
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Seoul");

    private final AccountRepository accountRepository;
    private final EmployeeRepository employeeRepository;
    private final EmployeeAffiliationHistoryRepository affiliationHistoryRepository;
    private final AuthSessionRepository authSessionRepository;
    private final FollowUpCaseRepository followUpCaseRepository;

    public EmployeeOffboardingService(AccountRepository accountRepository, EmployeeRepository employeeRepository,
            EmployeeAffiliationHistoryRepository affiliationHistoryRepository,
            AuthSessionRepository authSessionRepository, FollowUpCaseRepository followUpCaseRepository) {
        this.accountRepository = accountRepository;
        this.employeeRepository = employeeRepository;
        this.affiliationHistoryRepository = affiliationHistoryRepository;
        this.authSessionRepository = authSessionRepository;
        this.followUpCaseRepository = followUpCaseRepository;
    }

    /** 기업 소속과 안내 전·진행 중 사후관리를 한 트랜잭션에서 종료한다. */
    @Transactional
    public EmployeeOffboardingResponse resign(AuthenticatedAccount principal, Long employeeId,
            EmployeeOffboardingRequest request) {
        if (request.offboardingDate().isAfter(LocalDate.now(BUSINESS_ZONE))) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "퇴사일은 오늘 이후로 지정할 수 없습니다.");
        }

        Account actor = accountRepository.findById(principal.accountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
        Employee actorEmployee = actor.getEmployee();
        if (principal.role() != AccountRole.COMPANY_ADMIN || actor.getRole() != AccountRole.COMPANY_ADMIN
                || actorEmployee == null || !actorEmployee.isActive()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        Long companyId = actorEmployee.getCompany().getId();

        List<Account> companyAdmins = accountRepository.lockCompanyAdmins(companyId);
        if (companyAdmins.isEmpty()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }

        Employee employee = employeeRepository.findByIdAndCompanyIdForUpdate(employeeId, companyId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        if (!employee.isActive()) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        }

        Account departingAccount = accountRepository.findByEmployeeIdForUpdate(employeeId).orElse(null);
        if (departingAccount != null && departingAccount.getRole() == AccountRole.COMPANY_ADMIN
                && companyAdmins.size() <= 1) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "마지막 인사 담당자는 권한 이관 후 퇴사 처리할 수 있습니다.");
        }

        LocalDateTime endedAt = LocalDateTime.now(ZoneOffset.UTC);
        employee.resign(endedAt);
        employeeRepository.flush();
        affiliationHistoryRepository.saveAndFlush(
                EmployeeAffiliationHistory.record(employeeId, departingAccount, endedAt));

        if (departingAccount != null) {
            departingAccount.endEmployment();
            authSessionRepository.revokeAllByAccountId(departingAccount.getId(), endedAt);
        }

        List<FollowUpCase> activeCases = followUpCaseRepository
                .findPendingOrInProgressByEmployeeIdForUpdate(employeeId);
        activeCases.forEach(caseItem -> caseItem.closeForResignation(endedAt));

        log.info("Employee offboarding processed actorAccountId={} employeeId={} offboardingDate={} endedAt={}",
                principal.accountId(), employeeId, request.offboardingDate(), endedAt);
        return new EmployeeOffboardingResponse(
                employeeId,
                request.offboardingDate(),
                departingAccount == null ? null : departingAccount.getId(),
                departingAccount == null ? null : departingAccount.getRole(),
                activeCases.size(),
                endedAt.toInstant(ZoneOffset.UTC));
    }
}
