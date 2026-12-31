package com.teamwell.backend.followupconsultation;

import java.util.List;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 임직원 본인의 상담 일정 조회(API-EMP-014). 등록·완료·취소는 보건 담당자가 한다(FollowUpConsultationService).
 * 누구의 상담인지는 요청 값이 아니라 로그인한 계정으로 정한다(BE-23).
 */
@Service
public class MyConsultationService {

    private final AccountRepository accountRepository;
    private final MyConsultationReader reader;

    public MyConsultationService(AccountRepository accountRepository, MyConsultationReader reader) {
        this.accountRepository = accountRepository;
        this.reader = reader;
    }

    /** 목록 조건. status가 null이면 조건 없음이다. sort 예: "scheduledAt,desc". */
    public record ListCondition(ConsultationStatus status, int page, int size, String sort) {
    }

    /**
     * 내 상담 일정 목록. 없으면 빈 목록을 준다.
     *
     * @throws BusinessException AUTH_REQUIRED, FORBIDDEN(현재 소속 없음)
     */
    @Transactional(readOnly = true)
    public MyConsultationPageResponse list(AuthenticatedAccount principal, ListCondition condition) {
        Long employeeId = currentEmployeeId(principal);
        long totalCount = reader.count(employeeId, condition.status());
        List<MyConsultationListItemResponse> items = totalCount == 0 ? List.of()
                : reader.findItems(employeeId, condition.status(), condition.sort().endsWith(",asc"),
                        condition.page(), condition.size());
        int totalPages = (int) ((totalCount + condition.size() - 1) / condition.size());
        return new MyConsultationPageResponse(items, condition.page(), condition.size(), totalCount, totalPages);
    }

    // 역할은 보지 않는다. 인사·보건 담당자도 소속 임직원으로서 본인 상담을 본다.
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
