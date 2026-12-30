package com.teamwell.backend.dashboard;

import java.time.LocalDate;
import java.time.ZoneId;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 기업 인사 담당자에게 올해 정기검진 현황과 알림 발송 결과를 제공한다(API-CORP-001). */
@Service
public class CorpDashboardService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final AccountRepository accountRepository;
    private final CorpDashboardRepository dashboardRepository;

    public CorpDashboardService(AccountRepository accountRepository, CorpDashboardRepository dashboardRepository) {
        this.accountRepository = accountRepository;
        this.dashboardRepository = dashboardRepository;
    }

    @Transactional(readOnly = true)
    public CorpDashboardResponse get(AuthenticatedAccount principal) {
        if (principal.role() != AccountRole.COMPANY_ADMIN) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        Account account = accountRepository.findById(principal.accountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
        if (account.getRole() != principal.role() || account.getEmployee() == null
                || !account.getEmployee().isActive()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }

        long companyId = account.getEmployee().getCompany().getId();
        LocalDate today = LocalDate.now(SEOUL);
        short examYear = (short) today.getYear();
        CorpDashboardRepository.Counts counts = dashboardRepository.counts(companyId, examYear);
        Double completionRate = counts.assignmentCount() == 0 ? null
                : Math.round((double) counts.completedCount() / counts.assignmentCount() * 10000) / 10000.0;

        return new CorpDashboardResponse(
                counts.assignmentCount(),
                counts.completedCount(),
                counts.notExaminedCount(),
                counts.pendingConfirmationCount(),
                completionRate,
                dashboardRepository.findDueSoonNotExamined(companyId, examYear, today, today.plusDays(30)),
                dashboardRepository.findRecentNotifications(companyId, examYear));
    }
}
