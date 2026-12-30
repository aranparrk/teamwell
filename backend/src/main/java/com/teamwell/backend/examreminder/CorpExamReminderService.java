package com.teamwell.backend.examreminder;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import com.teamwell.backend.notification.DeliveryStatus;
import com.teamwell.backend.notification.DispatchResult;
import com.teamwell.backend.notification.Notification;
import com.teamwell.backend.notification.NotificationDelivery;
import com.teamwell.backend.notification.NotificationDeliveryRepository;
import com.teamwell.backend.notification.NotificationDispatcher;
import com.teamwell.backend.notification.NotificationRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 기업 인사 담당자의 수동 검진 독려와 발송 이력(API-CORP-018, 019). */
@Service
public class CorpExamReminderService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_FAILURE_REASON_LENGTH = 500;

    private final AccountRepository accountRepository;
    private final CorpExamReminderRepository reminderRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationDeliveryRepository deliveryRepository;
    private final NotificationDispatcher dispatcher;

    public CorpExamReminderService(AccountRepository accountRepository, CorpExamReminderRepository reminderRepository,
            NotificationRepository notificationRepository, NotificationDeliveryRepository deliveryRepository,
            NotificationDispatcher dispatcher) {
        this.accountRepository = accountRepository;
        this.reminderRepository = reminderRepository;
        this.notificationRepository = notificationRepository;
        this.deliveryRepository = deliveryRepository;
        this.dispatcher = dispatcher;
    }

    @Transactional
    public CorpExamReminderSendResponse send(AuthenticatedAccount principal, CorpExamReminderSendRequest request) {
        Long companyId = currentCompanyId(principal);
        short examYear = (short) LocalDate.now(SEOUL).getYear();
        List<Long> assignmentIds = List.copyOf(new LinkedHashSet<>(request.assignmentIds()));
        Set<Long> eligibleIds = reminderRepository.findEligibleAssignmentIds(companyId, examYear, assignmentIds)
                .stream().collect(Collectors.toSet());
        int sentCount = 0;
        int failedCount = 0;

        for (Long assignmentId : assignmentIds) {
            if (!eligibleIds.contains(assignmentId)) {
                failedCount++;
                continue;
            }
            Notification notification = notificationRepository.save(
                    Notification.examReminder(assignmentId, principal.accountId()));
            DispatchResult result = dispatcher.dispatch(notification);
            deliveryRepository.save(new NotificationDelivery(notification.getId(), result.status(),
                    truncate(result.failureReason())));
            if (result.status() == DeliveryStatus.SENT) {
                sentCount++;
            } else {
                failedCount++;
            }
        }
        return new CorpExamReminderSendResponse(assignmentIds.size(), sentCount, failedCount);
    }

    @Transactional(readOnly = true)
    public CorpExamReminderPageResponse list(AuthenticatedAccount principal, int page, int size) {
        Long companyId = currentCompanyId(principal);
        long totalCount = reminderRepository.countHistory(companyId);
        List<CorpExamReminderPageResponse.Item> items = totalCount == 0 ? List.of()
                : reminderRepository.findHistory(companyId, page, size);
        int totalPages = (int) ((totalCount + size - 1) / size);
        return new CorpExamReminderPageResponse(items, page, size, totalCount, totalPages);
    }

    private Long currentCompanyId(AuthenticatedAccount principal) {
        if (principal.role() != AccountRole.COMPANY_ADMIN) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        Account account = accountRepository.findById(principal.accountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
        if (account.getRole() != principal.role() || account.getEmployee() == null
                || !account.getEmployee().isActive()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return account.getEmployee().getCompany().getId();
    }

    private String truncate(String reason) {
        return reason == null || reason.length() <= MAX_FAILURE_REASON_LENGTH
                ? reason : reason.substring(0, MAX_FAILURE_REASON_LENGTH);
    }
}
