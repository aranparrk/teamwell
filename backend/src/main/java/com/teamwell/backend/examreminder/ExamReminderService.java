package com.teamwell.backend.examreminder;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.examsubmission.ExamSubmissionService;
import com.teamwell.backend.examsubmission.SelfHandlingPolicy;
import com.teamwell.backend.followup.FollowUpCase;
import com.teamwell.backend.followup.FollowUpCaseRepository;
import com.teamwell.backend.followup.FollowUpStatus;
import com.teamwell.backend.followupguidance.AdditionalExamDueDate;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import com.teamwell.backend.notification.DeliveryStatus;
import com.teamwell.backend.notification.DispatchResult;
import com.teamwell.backend.notification.Notification;
import com.teamwell.backend.notification.NotificationDelivery;
import com.teamwell.backend.notification.NotificationDeliveryRepository;
import com.teamwell.backend.notification.NotificationDispatcher;
import com.teamwell.backend.notification.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 추가검진 결과지 미제출 재안내. 보건 담당자가 직접 보내는 것(API-HEALTH-019)과, 제출 기한 다음 평일
 * 오전 9시(한국)부터 한 번 보내는 자동 알림이다.
 * <p>
 * 둘 다 사후관리 건 행을 잠근 뒤 상태를 읽으므로 관리 완료와 겹치지 않고 같은 알림이 두 번 만들어지지 않는다.
 * 잠근 뒤에 다른 요청이 커밋한 값을 봐야 해서 READ COMMITTED로 처리한다.
 */
@Service
public class ExamReminderService {

    private static final Logger log = LoggerFactory.getLogger(ExamReminderService.class);

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalTime AUTOMATIC_SEND_FROM = LocalTime.of(9, 0);
    // 처음 한 번과 재시도 3번(HEALTH 명세 2.2).
    private static final int MAX_AUTOMATIC_ATTEMPTS = 4;
    private static final int MAX_FAILURE_REASON_LENGTH = 500;
    private static final String TITLE = "추가검진 결과지 제출 안내";
    private static final DateTimeFormatter DUE_ON_FORMAT = DateTimeFormatter.ofPattern("MM월 dd일");

    private final ExamReminderReader reader;
    private final ExamSubmissionService examSubmissionService;
    private final FollowUpCaseRepository caseRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationDeliveryRepository deliveryRepository;
    private final NotificationDispatcher dispatcher;
    private final TransactionTemplate perReminder;
    private final SelfHandlingPolicy selfHandlingPolicy;

    public ExamReminderService(ExamReminderReader reader, ExamSubmissionService examSubmissionService,
            FollowUpCaseRepository caseRepository, NotificationRepository notificationRepository,
            NotificationDeliveryRepository deliveryRepository, NotificationDispatcher dispatcher,
            PlatformTransactionManager transactionManager,
            SelfHandlingPolicy selfHandlingPolicy) {
        this.reader = reader;
        this.examSubmissionService = examSubmissionService;
        this.caseRepository = caseRepository;
        this.notificationRepository = notificationRepository;
        this.deliveryRepository = deliveryRepository;
        this.dispatcher = dispatcher;
        this.perReminder = new TransactionTemplate(transactionManager);
        this.perReminder.setIsolationLevel(Isolation.READ_COMMITTED.value());
        this.selfHandlingPolicy = selfHandlingPolicy;
    }

    /**
     * 보건 담당자가 직접 다시 알린다. 검사 순서: 추가검진 확인(404: 없음·다른 기업·퇴사자·추가검진 아님)
     * → 처리할 수 없는 본인 건(403) → 건 상태(409) → 제출 기한(409) → 이미 제출(409). 반려된 뒤 다시 내지 않은 직원에게는 보낼 수 있다.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ExamReminderResponse remind(AuthenticatedAccount principal, Long assignmentId) {
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        ExamReminderReader.Target found = reader.find(assignmentId)
                .filter(target -> target.companyId().equals(viewer.companyId()))
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        FollowUpCase followUpCase = caseRepository.findInCompanyForUpdate(found.caseId(), viewer.companyId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        // 잠금을 기다리는 동안 결과지가 들어왔을 수 있어 다시 읽는다.
        ExamReminderReader.Target target = reader.find(assignmentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));

        selfHandlingPolicy.requireAllowed(viewer, followUpCase.getEmployee().getId());
        requireInProgress(followUpCase);
        if (target.dueOn() == null || !target.dueOn().isBefore(LocalDate.now(SEOUL))) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "제출 기한이 지난 뒤에 다시 알릴 수 있습니다.");
        }
        requireNotSubmitted(target);

        Notification notification = save(target, viewer.accountId());
        DeliveryStatus status = deliver(notification);
        return new ExamReminderResponse(notification.getId(), status);
    }

    /**
     * 실패한 추가검진 재안내를 다시 보내기(API-HEALTH-016) 전에 지금도 보낼 수 있는지 확인한다.
     * 추가검진이 아니면 아무것도 확인하지 않는다. 부르는 쪽의 트랜잭션 안에서 건 행을 잠근다.
     *
     * @throws BusinessException 409: 관리 중이 아니거나 이미 결과지를 냄
     */
    public void requireRetryable(long assignmentId, long companyId) {
        reader.find(assignmentId).ifPresent(found -> {
            FollowUpCase followUpCase = caseRepository.findInCompanyForUpdate(found.caseId(), companyId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
            requireInProgress(followUpCase);
            requireNotSubmitted(found);
        });
    }

    /**
     * 지금 보내야 할 자동 알림을 보낸다. 주말·공휴일이거나 오전 9시 전이면 아무것도 하지 않는다.
     * 여러 번 불러도 추가검진마다 알림은 하나이고, 실패한 알림은 같은 알림으로 3번까지 다시 보낸다.
     * 한 건이 실패해도 나머지는 계속 처리한다.
     */
    public void sendAutomaticReminders(Instant now) {
        ZonedDateTime seoulNow = now.atZone(SEOUL);
        LocalDate today = seoulNow.toLocalDate();
        if (seoulNow.toLocalTime().isBefore(AUTOMATIC_SEND_FROM)
                || !AdditionalExamDueDate.isBusinessDay(today, reader::isHoliday)) {
            return;
        }
        for (Long assignmentId : reader.findAutomaticCandidates(today, MAX_AUTOMATIC_ATTEMPTS, null)) {
            try {
                perReminder.executeWithoutResult(tx -> sendAutomatically(assignmentId, today));
            } catch (RuntimeException e) {
                // 다음 실행 때 다시 대상이 된다. 직원 정보는 로그에 남기지 않는다(COM-08).
                log.error("추가검진 자동 재안내에 실패했습니다. assignmentId={}", assignmentId, e);
            }
        }
    }

    private void sendAutomatically(Long assignmentId, LocalDate today) {
        ExamReminderReader.Target found = reader.find(assignmentId).orElse(null);
        if (found == null) {
            return;
        }
        caseRepository.findInCompanyForUpdate(found.caseId(), found.companyId());
        // 대상을 고른 뒤 상태가 바뀌었을 수 있어 잠근 뒤에 다시 확인한다.
        if (reader.findAutomaticCandidates(today, MAX_AUTOMATIC_ATTEMPTS, assignmentId).isEmpty()) {
            return;
        }
        Notification notification = reader.findAutomaticNotificationId(assignmentId)
                .map(id -> notificationRepository.findById(id).orElseThrow())
                .orElseGet(() -> save(found, null));
        deliver(notification);
    }

    private void requireInProgress(FollowUpCase followUpCase) {
        if (followUpCase.getStatus() != FollowUpStatus.IN_PROGRESS) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "관리 중인 사후관리 건만 다시 알릴 수 있습니다.");
        }
    }

    private void requireNotSubmitted(ExamReminderReader.Target target) {
        if (target.submission() == ExamReminderReader.SubmissionState.SUBMITTED) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "이미 결과지를 낸 추가검진입니다.");
        }
    }

    private Notification save(ExamReminderReader.Target target, Long createdByAccountId) {
        String body = target.employeeName() + " 님, 추가검진 결과지 제출 기한(" + DUE_ON_FORMAT.format(target.dueOn())
                + ")이 지났어요. 확진검사를 받으셨다면 결과지를 올려 주세요. 아직 받지 않으셨다면 가까운 병원에서 검사를 받아 보세요.";
        return notificationRepository.save(
                Notification.examReminder(target.assignmentId(), createdByAccountId, TITLE, body));
    }

    private DeliveryStatus deliver(Notification notification) {
        DispatchResult result = dispatcher.dispatch(notification);
        String reason = result.failureReason();
        if (reason != null && reason.length() > MAX_FAILURE_REASON_LENGTH) {
            reason = reason.substring(0, MAX_FAILURE_REASON_LENGTH);
        }
        deliveryRepository.save(new NotificationDelivery(notification.getId(), result.status(), reason));
        return result.status();
    }
}
