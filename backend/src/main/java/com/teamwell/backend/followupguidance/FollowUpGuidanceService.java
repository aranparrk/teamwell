package com.teamwell.backend.followupguidance;

import java.time.Instant;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.examreminder.ExamReminderService;
import com.teamwell.backend.examsubmission.ExamSubmissionService;
import com.teamwell.backend.examsubmission.SelfHandlingPolicy;
import com.teamwell.backend.followup.FollowUpCase;
import com.teamwell.backend.followup.FollowUpCaseRepository;
import com.teamwell.backend.followup.FollowUpStatus;
import com.teamwell.backend.followupdraft.FollowUpDraft;
import com.teamwell.backend.followupdraft.FollowUpDraftRepository;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 보건 담당자의 사후관리 안내 발송·재안내(API-HEALTH-015)와 발송 실패 알림 다시 보내기(API-HEALTH-016).
 * 어느 기업의 자료를 볼지는 요청 값이 아니라 로그인한 계정으로 정한다(BE-23).
 * 모든 처리가 한 트랜잭션이라, 예상하지 못한 오류가 나면 알림·상태·추가검진이 함께 되돌려진다.
 */
@Service
public class FollowUpGuidanceService {

    // notification_deliveries.failure_reason이 VARCHAR(500)이다.
    private static final int MAX_FAILURE_REASON_LENGTH = 500;

    private final ExamSubmissionService examSubmissionService;
    private final FollowUpCaseRepository caseRepository;
    private final FollowUpDraftRepository draftRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationDeliveryRepository deliveryRepository;
    private final NotificationDispatcher dispatcher;
    private final AdditionalExamCreator additionalExamCreator;
    private final FollowUpGuidanceReader reader;
    private final ExamReminderService examReminderService;
    private final SelfHandlingPolicy selfHandlingPolicy;

    public FollowUpGuidanceService(ExamSubmissionService examSubmissionService,
            FollowUpCaseRepository caseRepository, FollowUpDraftRepository draftRepository,
            NotificationRepository notificationRepository, NotificationDeliveryRepository deliveryRepository,
            NotificationDispatcher dispatcher, AdditionalExamCreator additionalExamCreator,
            FollowUpGuidanceReader reader, ExamReminderService examReminderService,
            SelfHandlingPolicy selfHandlingPolicy) {
        this.examSubmissionService = examSubmissionService;
        this.caseRepository = caseRepository;
        this.draftRepository = draftRepository;
        this.notificationRepository = notificationRepository;
        this.deliveryRepository = deliveryRepository;
        this.dispatcher = dispatcher;
        this.additionalExamCreator = additionalExamCreator;
        this.reader = reader;
        this.examReminderService = examReminderService;
        this.selfHandlingPolicy = selfHandlingPolicy;
    }

    /**
     * 검토 완료된 초안으로 안내를 만들어 보낸다. 검사 순서: 건·초안 확인(404) → 처리할 수 없는 본인 건(403) → 건 상태(409) → 다른 건의 초안(409)
     * → 첫 발송의 병원 검사 여부(400) → 검토 완료 여부(409).
     * <p>
     * 건 행을 먼저 잠그고 상태를 읽으므로 같은 건에 동시에 두 번 들어와도 추가검진은 한 번만 만들어진다.
     * 나중 요청은 앞 요청이 바꾼 "관리 중" 상태를 보고 재안내로 처리된다.
     * 발송에 성공하고 건이 "안내 전"이었을 때만 상태를 바꾸고 추가검진을 만든다. 발송에 실패하면 기록만 남긴다.
     */
    @Transactional
    public FollowUpGuidanceSendResponse send(AuthenticatedAccount principal, Long caseId,
            FollowUpGuidanceSendRequest request) {
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        FollowUpCase followUpCase = caseRepository.findInCompanyForUpdate(caseId, viewer.companyId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        FollowUpDraft draft = draftRepository.findInCompany(request.draftId(), viewer.companyId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));

        selfHandlingPolicy.requireAllowed(viewer, followUpCase.getEmployee().getId());

        boolean firstSend = followUpCase.getStatus() == FollowUpStatus.PENDING;
        if (!firstSend && followUpCase.getStatus() != FollowUpStatus.IN_PROGRESS) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "이미 완료되었거나 취소된 사후관리 건에는 안내를 보낼 수 없습니다.");
        }
        if (!draft.getFollowUpCase().getId().equals(followUpCase.getId())) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "이 사후관리 건의 초안이 아닙니다.");
        }
        if (firstSend && request.needsAdditionalExam() == null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "병원 검사가 필요한지 선택해 주세요.");
        }
        if (!draft.isReviewed()) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "검토 완료한 초안만 보낼 수 있습니다. 검토 완료 후 다시 시도해 주세요.");
        }

        String body = GuidanceBodyRenderer.render(draft.effectiveBody(), followUpCase.getEmployee().getName());
        Notification notification = notificationRepository.save(Notification.followUpGuidance(
                followUpCase.getId(), draft.getId(), viewer.accountId(), request.title().strip(), body));
        DispatchResult result = dispatcher.dispatch(notification);
        deliveryRepository.save(new NotificationDelivery(notification.getId(), result.status(),
                truncate(result.failureReason())));

        FollowUpGuidanceSendResponse.AdditionalExam additionalExam = null;
        if (result.status() == DeliveryStatus.SENT && firstSend) {
            additionalExam = applyFirstSendSuccess(followUpCase, request.needsAdditionalExam());
        }
        return new FollowUpGuidanceSendResponse(notification.getId(), result.status(), followUpCase.getStatus(),
                additionalExam);
    }

    /**
     * 안내 전 건의 안내가 처음 발송에 성공했을 때의 처리. 관리 중으로 바꾸고, 병원 검사가 필요하면 추가검진을 만든다.
     * 처음 보내기(015)와 실패한 안내 다시 보내기(016)가 똑같이 처리하도록 한 곳에 둔다.
     * 반드시 건 행을 잠근 트랜잭션 안에서 불러야 한다.
     *
     * @return 만든 추가검진. 만들지 않았으면 null
     */
    private FollowUpGuidanceSendResponse.AdditionalExam applyFirstSendSuccess(FollowUpCase followUpCase,
            Boolean needsAdditionalExam) {
        followUpCase.startManagement();
        if (!Boolean.TRUE.equals(needsAdditionalExam)) {
            return null;
        }
        AdditionalExamCreator.Created created = additionalExamCreator.create(followUpCase, Instant.now());
        return new FollowUpGuidanceSendResponse.AdditionalExam(created.assignmentId(), created.roundNo(),
                created.dueOn());
    }

    /**
     * 발송에 실패한 알림을 같은 알림으로 다시 보낸다(API-HEALTH-016). 시도할 때마다 발송 기록이 한 줄 쌓인다.
     * 검사 순서: 알림 확인(404: 없음·다른 기업·퇴사자·보건 담당자가 만들지 않음) → 처리할 수 없는 본인 알림(403) → 건 상태(409) → 이미 성공한 알림(409)
     * → 안내 전 건의 병원 검사 여부(400). 추가검진 재안내는 관리 중이 아니거나 결과지를 냈으면 409다.
     * <p>
     * 사후관리 안내는 발송(015)과 같은 건 행 잠금을 쓰고, 그 밖의 알림은 알림 행을 잠근다.
     * 성공 기록을 잠금 읽기로 확인하므로 동시에 두 번 눌러도 한 번만 성공하고 나머지는 409다.
     */
    @Transactional
    public NotificationDeliveryRetryResponse retry(AuthenticatedAccount principal, Long notificationId,
            NotificationDeliveryRetryRequest request) {
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        FollowUpGuidanceReader.RetryTarget target = reader.findRetryTarget(viewer.companyId(), notificationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        selfHandlingPolicy.requireAllowed(viewer, target.employeeId());

        FollowUpCase followUpCase = null;
        if (target.caseId() != null) {
            followUpCase = caseRepository.findInCompanyForUpdate(target.caseId(), viewer.companyId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        } else {
            if (target.type() == NotificationType.EXAM_REMINDER) {
                examReminderService.requireRetryable(target.assignmentId(), viewer.companyId());
            }
            reader.lockNotification(notificationId);
        }
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));

        boolean firstSend = followUpCase != null && followUpCase.getStatus() == FollowUpStatus.PENDING;
        if (followUpCase != null && !firstSend && followUpCase.getStatus() != FollowUpStatus.IN_PROGRESS) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "이미 완료되었거나 취소된 사후관리 건의 안내는 다시 보낼 수 없습니다.");
        }
        if (reader.hasSentDeliveryForUpdate(notificationId)) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "이미 보낸 알림입니다. 화면을 새로 고쳐 주세요.");
        }
        Boolean needsAdditionalExam = request == null ? null : request.needsAdditionalExam();
        if (firstSend && needsAdditionalExam == null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "병원 검사가 필요한지 선택해 주세요.");
        }

        DispatchResult result = dispatcher.dispatch(notification);
        deliveryRepository.save(new NotificationDelivery(notification.getId(), result.status(),
                truncate(result.failureReason())));

        FollowUpGuidanceSendResponse.AdditionalExam additionalExam = null;
        if (result.status() == DeliveryStatus.SENT && firstSend) {
            additionalExam = applyFirstSendSuccess(followUpCase, needsAdditionalExam);
        }
        return new NotificationDeliveryRetryResponse(result.status(),
                followUpCase == null ? null : followUpCase.getStatus(), additionalExam);
    }

    private String truncate(String reason) {
        if (reason == null || reason.length() <= MAX_FAILURE_REASON_LENGTH) {
            return reason;
        }
        return reason.substring(0, MAX_FAILURE_REASON_LENGTH);
    }
}
