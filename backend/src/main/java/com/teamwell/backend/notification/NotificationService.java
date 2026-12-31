package com.teamwell.backend.notification;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.followup.UtcTimes;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로그인한 사람이 받은 알림 조회와 읽음 처리(API-COMMON-001, 002).
 * 누구의 알림인지는 요청 값이 아니라 로그인한 계정으로 정한다(BE-23).
 */
@Service
public class NotificationService {

    private final AccountRepository accountRepository;
    private final MyNotificationReader reader;

    public NotificationService(AccountRepository accountRepository, MyNotificationReader reader) {
        this.accountRepository = accountRepository;
        this.reader = reader;
    }

    /**
     * 받은 알림 목록(API-COMMON-001). 없으면 빈 목록을 준다. 조회만 하고 읽음 처리는 하지 않는다.
     *
     * @throws BusinessException AUTH_REQUIRED, FORBIDDEN(현재 소속 없음)
     */
    @Transactional(readOnly = true)
    public NotificationPageResponse list(AuthenticatedAccount principal, boolean unreadOnly, int page, int size) {
        Optional<Long> employeeId = currentEmployeeId(principal);
        if (employeeId.isEmpty()) {
            return new NotificationPageResponse(List.of(), page, size, 0, 0);
        }
        long totalCount = reader.count(employeeId.get(), unreadOnly);
        List<NotificationResponse> items = totalCount == 0 ? List.of()
                : reader.findItems(employeeId.get(), unreadOnly, page, size);
        int totalPages = (int) ((totalCount + size - 1) / size);
        return new NotificationPageResponse(items, page, size, totalCount, totalPages);
    }

    /**
     * 알림을 읽음 처리한다(API-COMMON-002). 이미 읽은 알림이면 처음 읽은 시각을 그대로 돌려준다.
     *
     * @throws BusinessException AUTH_REQUIRED, FORBIDDEN(현재 소속 없음),
     *         RESOURCE_NOT_FOUND(없거나 발송되지 않았거나 다른 사람의 알림)
     */
    @Transactional
    public NotificationReadResponse markRead(AuthenticatedAccount principal, Long notificationId) {
        MyNotificationReader.ReadState state = currentEmployeeId(principal)
                .flatMap(employeeId -> reader.findForUpdate(employeeId, notificationId))
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        if (state.readAt() != null) {
            return new NotificationReadResponse(notificationId, state.readAt());
        }
        // DB 칸(DATETIME)이 초까지만 저장하므로, 지금 응답과 다음 조회의 시각이 같도록 초 아래를 버린다.
        LocalDateTime readAt = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
        reader.updateReadAt(notificationId, readAt);
        return new NotificationReadResponse(notificationId, UtcTimes.toInstant(readAt));
    }

    // 인사·보건 담당자도 소속 임직원으로서 본인 알림을 받는다. 운영자는 직원이 아니라 받을 알림이 없으므로 비어 있다.
    private Optional<Long> currentEmployeeId(AuthenticatedAccount principal) {
        Account account = accountRepository.findById(principal.accountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
        Employee employee = account.getEmployee();
        if (employee == null) {
            return Optional.empty();
        }
        if (!employee.isActive()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return Optional.of(employee.getId());
    }
}
