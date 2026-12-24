package com.teamwell.backend.followupguidance;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.followup.FollowUpStatus;
import com.teamwell.backend.followup.UtcTimes;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 임직원 본인의 사후관리 안내 조회와 실천 항목 체크(API-EMP-011~013).
 * 누구의 안내인지는 요청 값이 아니라 로그인한 계정으로 정한다(BE-23).
 * 읽음 처리는 하지 않는다. 화면이 공통 알림 API(API-COMMON-002)를 따로 부른다.
 */
@Service
public class MyFollowUpGuidanceService {

    private final AccountRepository accountRepository;
    private final MyFollowUpGuidanceReader reader;

    public MyFollowUpGuidanceService(AccountRepository accountRepository, MyFollowUpGuidanceReader reader) {
        this.accountRepository = accountRepository;
        this.reader = reader;
    }

    /** 목록 조건. keyword가 null이면 조건 없음이다. sort 예: "sentAt,desc". */
    public record ListCondition(String keyword, int page, int size, String sort) {
    }

    /**
     * 받은 안내 목록(API-EMP-011). 없으면 빈 목록을 준다.
     *
     * @throws BusinessException AUTH_REQUIRED, FORBIDDEN(현재 소속 없음)
     */
    @Transactional(readOnly = true)
    public MyFollowUpGuidancePageResponse list(AuthenticatedAccount principal, ListCondition condition) {
        Long employeeId = currentEmployeeId(principal);
        String keyword = condition.keyword() == null ? "" : condition.keyword().strip();
        long totalCount = reader.count(employeeId, keyword);
        List<MyFollowUpGuidanceListItemResponse> items = totalCount == 0 ? List.of()
                : reader.findItems(employeeId, keyword, condition.sort().endsWith(",asc"), condition.page(),
                        condition.size());
        int totalPages = (int) ((totalCount + condition.size() - 1) / condition.size());
        return new MyFollowUpGuidancePageResponse(items, condition.page(), condition.size(), totalCount, totalPages);
    }

    /**
     * 받은 안내 한 건의 본문과 실천 체크리스트(API-EMP-012).
     *
     * @throws BusinessException AUTH_REQUIRED, FORBIDDEN, RESOURCE_NOT_FOUND(없거나 발송 실패거나 다른 사람의 안내)
     */
    @Transactional(readOnly = true)
    public MyFollowUpGuidanceDetailResponse getDetail(AuthenticatedAccount principal, Long notificationId) {
        MyFollowUpGuidanceReader.DetailRow row = reader.findDetail(currentEmployeeId(principal), notificationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        return new MyFollowUpGuidanceDetailResponse(row.notificationId(), row.caseId(), row.caseStatus(), row.title(),
                row.body(), row.sentAt(), reader.findChecklistItems(row.caseId()));
    }

    /**
     * 실천 항목을 완료하거나 해제한다(API-EMP-013). 이미 같은 상태면 저장된 완료 시각을 그대로 돌려준다.
     * 모두 완료해도 사후관리는 끝나지 않는다. 종료는 보건 담당자가 한다.
     *
     * @throws BusinessException AUTH_REQUIRED, FORBIDDEN, RESOURCE_NOT_FOUND(없거나 다른 사람의 항목),
     *         INVALID_STATE(완료되거나 취소된 사후관리)
     */
    @Transactional
    public ChecklistItemUpdateResponse updateChecklistItem(AuthenticatedAccount principal, Long itemId,
            boolean completed) {
        MyFollowUpGuidanceReader.ChecklistItemState item = reader
                .findChecklistItemForUpdate(currentEmployeeId(principal), itemId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        if (item.caseStatus() == FollowUpStatus.COMPLETED || item.caseStatus() == FollowUpStatus.CANCELED) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "이미 끝난 사후관리라 실천 항목을 바꿀 수 없습니다.");
        }
        if (completed == (item.completedAt() != null)) {
            return new ChecklistItemUpdateResponse(itemId, item.completedAt());
        }
        // DB 칸(DATETIME)이 초까지만 저장하므로, 지금 응답과 다음 조회의 시각이 같도록 초 아래를 버린다.
        LocalDateTime completedAt = completed
                ? LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS) : null;
        reader.updateCompletedAt(itemId, completedAt);
        return new ChecklistItemUpdateResponse(itemId, UtcTimes.toInstant(completedAt));
    }

    // 역할은 보지 않는다. 인사·보건 담당자도 소속 임직원으로서 본인 안내를 본다.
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
