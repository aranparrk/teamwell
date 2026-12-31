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
import com.teamwell.backend.notification.NotificationType;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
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
        if (request.notificationType() != NotificationType.EXAM_REMINDER) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "검진 독려 알림 종류는 EXAM_REMINDER만 지원해요.");
        }
        short examYear = (short) LocalDate.now(SEOUL).getYear();
        boolean allNotExamined = Boolean.TRUE.equals(request.allNotExamined());
        List<Long> assignmentIds;
        Set<Long> eligibleIds;
        if (allNotExamined) {
            assignmentIds = reminderRepository.findAllEligibleAssignmentIds(companyId, examYear);
            eligibleIds = Set.copyOf(assignmentIds);
        } else {
            assignmentIds = request.assignmentIds() == null ? List.of()
                    : List.copyOf(new LinkedHashSet<>(request.assignmentIds()));
            if (assignmentIds.isEmpty()) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, "독려할 검진 대상을 선택해 주세요.");
            }
            eligibleIds = reminderRepository.findEligibleAssignmentIds(companyId, examYear, assignmentIds)
                    .stream().collect(Collectors.toSet());
        }
        int sentCount = 0;
        int failedCount = 0;

        for (Long assignmentId : assignmentIds) {
            if (!eligibleIds.contains(assignmentId)) {
                failedCount++;
                continue;
            }
            Notification notification = notificationRepository.save(
                    Notification.examReminder(assignmentId, principal.accountId(), request.message()));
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

    @Transactional
    public CorpExamReminderRetryResponse retry(AuthenticatedAccount principal, Long notificationId) {
        Long companyId = currentCompanyId(principal);
        if (!reminderRepository.lockRetryableNotification(companyId, notificationId)) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        DeliveryStatus latestStatus = reminderRepository.findLatestDeliveryStatusForUpdate(notificationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_STATE,
                        "실패한 발송 기록이 있는 알림만 다시 보낼 수 있어요."));
        if (latestStatus != DeliveryStatus.FAILED) {
            throw new BusinessException(ErrorCode.INVALID_STATE,
                    "가장 최근 발송이 실패한 알림만 다시 보낼 수 있어요.");
        }

        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        DispatchResult result = dispatcher.dispatch(notification);
        deliveryRepository.save(new NotificationDelivery(notificationId, result.status(),
                truncate(result.failureReason())));
        CorpExamReminderRepository.DeliveryAttempt attempt = reminderRepository.findLatestDeliveryAttempt(notificationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR));
        return new CorpExamReminderRetryResponse(attempt.notificationId(), attempt.deliveryStatus(),
                attempt.attemptedAt(), attempt.failureReason());
    }

    @Transactional(readOnly = true)
    public CorpExamReminderPageResponse list(AuthenticatedAccount principal, Long employeeId,
            NotificationType notificationType, DeliveryStatus deliveryStatus, LocalDate startDate, LocalDate endDate,
            int page, int size) {
        Long companyId = currentCompanyId(principal);
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "시작일은 종료일보다 늦을 수 없어요.");
        }
        CorpExamReminderRepository.HistoryFilter filter = new CorpExamReminderRepository.HistoryFilter(employeeId,
                notificationType, deliveryStatus, startDate == null ? null : startDate.atStartOfDay(SEOUL)
                        .withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime(),
                endDate == null ? null : endDate.plusDays(1).atStartOfDay(SEOUL)
                        .withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime());
        long totalCount = reminderRepository.countHistory(companyId, filter);
        List<CorpExamReminderPageResponse.Item> items = totalCount == 0 ? List.of()
                : reminderRepository.findHistory(companyId, filter, page, size);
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
