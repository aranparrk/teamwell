package com.teamwell.backend.dashboard;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 내 건강 대시보드(API-EMP-001). 조회만 하고 아무것도 바꾸지 않는다.
 * 누구의 자료인지는 요청 값이 아니라 로그인한 계정으로 정한다(BE-23).
 */
@Service
public class MyDashboardService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final AccountRepository accountRepository;
    private final MyDashboardRepository repository;

    public MyDashboardService(AccountRepository accountRepository, MyDashboardRepository repository) {
        this.accountRepository = accountRepository;
        this.repository = repository;
    }

    /**
     * 본인의 검진·사후관리·상담·알림 요약. 자료가 없으면 객체는 null, 개수는 0으로 준다.
     *
     * @throws BusinessException AUTH_REQUIRED, FORBIDDEN(현재 소속 없음)
     */
    @Transactional(readOnly = true)
    public MyDashboardResponse get(AuthenticatedAccount principal) {
        Long employeeId = currentEmployeeId(principal);
        return new MyDashboardResponse(
                repository.findRegularExam(employeeId, LocalDate.now(SEOUL).getYear()).orElse(null),
                repository.summarizeActiveFollowUps(employeeId),
                repository.findNextConsultation(employeeId, LocalDateTime.now(ZoneOffset.UTC)).orElse(null),
                repository.countUnreadNotifications(employeeId));
    }

    // 역할은 보지 않는다. 인사·보건 담당자도 소속 임직원으로서 본인 대시보드를 본다.
    private Long currentEmployeeId(AuthenticatedAccount principal) {
        Account account = accountRepository.findById(principal.accountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
        Employee employee = account.getEmployee();
        if (employee == null || !employee.isActive()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return employee.getId();
    }
}
