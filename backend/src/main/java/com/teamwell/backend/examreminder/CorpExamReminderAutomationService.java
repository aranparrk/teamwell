package com.teamwell.backend.examreminder;

import com.teamwell.backend.notification.DispatchResult;
import com.teamwell.backend.notification.Notification;
import com.teamwell.backend.notification.NotificationDelivery;
import com.teamwell.backend.notification.NotificationDeliveryRepository;
import com.teamwell.backend.notification.NotificationDispatcher;
import com.teamwell.backend.notification.NotificationRepository;
import com.teamwell.backend.followupguidance.AdditionalExamDueDate;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.support.TransactionTemplate;

/** D-14·D-7·D-1에 정기검진 미수검자에게 자동 독려를 보낸다. */
@Service
public class CorpExamReminderAutomationService {

    private static final Logger log = LoggerFactory.getLogger(CorpExamReminderAutomationService.class);
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalTime SEND_FROM = LocalTime.of(9, 0);
    private static final List<Long> DAYS_BEFORE_DUE = List.of(14L, 7L, 1L);
    private static final int MAX_FAILURE_REASON_LENGTH = 500;

    private final CorpExamReminderAutomationRepository automationRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationDeliveryRepository deliveryRepository;
    private final NotificationDispatcher dispatcher;
    private final TransactionTemplate perAssignment;

    public CorpExamReminderAutomationService(CorpExamReminderAutomationRepository automationRepository,
            NotificationRepository notificationRepository, NotificationDeliveryRepository deliveryRepository,
            NotificationDispatcher dispatcher, PlatformTransactionManager transactionManager) {
        this.automationRepository = automationRepository;
        this.notificationRepository = notificationRepository;
        this.deliveryRepository = deliveryRepository;
        this.dispatcher = dispatcher;
        this.perAssignment = new TransactionTemplate(transactionManager);
        this.perAssignment.setIsolationLevel(Isolation.READ_COMMITTED.value());
    }

    /** 오전 9시 이후 실행한다. 매분 실행하므로 9시 시점에 서버가 꺼져 있어도 당일 재기동 후 보낸다. */
    public void sendDailyReminders(Instant now) {
        var seoulNow = now.atZone(SEOUL);
        if (seoulNow.toLocalTime().isBefore(SEND_FROM)) {
            return;
        }
        processDate(seoulNow.toLocalDate());
    }

    /** 지정한 서울 날짜에 해당하는 대상만 처리한다. 같은 날 여러 번 불러도 대상당 알림은 하나다. */
    void processDate(LocalDate today) {
        if (!AdditionalExamDueDate.isBusinessDay(today, automationRepository::isHoliday)) {
            return;
        }
        List<LocalDate> dueDates = dueDatesToRemind(today);
        LocalDateTime startUtc = today.atStartOfDay(SEOUL).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        LocalDateTime endUtc = today.plusDays(1).atStartOfDay(SEOUL).withZoneSameInstant(ZoneOffset.UTC)
                .toLocalDateTime();

        for (Long assignmentId : automationRepository.findCandidates(dueDates)) {
            try {
                perAssignment.executeWithoutResult(transaction -> sendIfStillEligible(
                        assignmentId, dueDates, startUtc, endUtc));
            } catch (RuntimeException exception) {
                log.error("정기검진 자동 독려 발송에 실패했습니다. assignmentId={}", assignmentId, exception);
            }
        }
    }

    private void sendIfStillEligible(long assignmentId, List<LocalDate> dueDates,
            LocalDateTime startUtc, LocalDateTime endUtc) {
        if (!automationRepository.lockIfEligible(assignmentId, dueDates)
                || automationRepository.hasReminderCreatedDuring(assignmentId, startUtc, endUtc)) {
            return;
        }
        Notification notification = notificationRepository.save(Notification.examReminder(assignmentId, null, null));
        DispatchResult result = dispatcher.dispatch(notification);
        String reason = result.failureReason();
        if (reason != null && reason.length() > MAX_FAILURE_REASON_LENGTH) {
            reason = reason.substring(0, MAX_FAILURE_REASON_LENGTH);
        }
        deliveryRepository.save(new NotificationDelivery(notification.getId(), result.status(), reason));
    }

    private List<LocalDate> dueDatesToRemind(LocalDate today) {
        Set<LocalDate> dueDates = new LinkedHashSet<>();
        LocalDate scheduledDate = today;
        while (true) {
            for (Long daysBeforeDue : DAYS_BEFORE_DUE) {
                LocalDate dueDate = scheduledDate.plusDays(daysBeforeDue);
                if (!dueDate.isBefore(today)) {
                    dueDates.add(dueDate);
                }
            }

            LocalDate previousDate = scheduledDate.minusDays(1);
            if (AdditionalExamDueDate.isBusinessDay(previousDate, automationRepository::isHoliday)) {
                break;
            }
            scheduledDate = previousDate;
        }
        return List.copyOf(dueDates);
    }
}
