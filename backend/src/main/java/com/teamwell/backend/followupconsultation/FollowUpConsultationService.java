package com.teamwell.backend.followupconsultation;

import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.teamwell.backend.examsubmission.ExamSubmissionService;
import com.teamwell.backend.examsubmission.SelfHandlingPolicy;
import com.teamwell.backend.followup.FollowUpCase;
import com.teamwell.backend.followup.FollowUpCaseRepository;
import com.teamwell.backend.followup.FollowUpStatus;
import com.teamwell.backend.followup.UtcTimes;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.notification.DispatchResult;
import com.teamwell.backend.notification.Notification;
import com.teamwell.backend.notification.NotificationDelivery;
import com.teamwell.backend.notification.NotificationDeliveryRepository;
import com.teamwell.backend.notification.NotificationDispatcher;
import com.teamwell.backend.notification.NotificationRepository;

/**
 * 보건 담당자의 상담 일정 등록·완료·취소(API-HEALTH-020, 021).
 * 어느 기업의 자료를 볼지는 로그인한 계정으로 정하고(BE-23), 다른 기업·퇴사자·없는 건은 모두 404로 답한다.
 */
@Service
public class FollowUpConsultationService {

    // 직원이 읽는 알림에는 한국 시간으로 적는다.
    private static final DateTimeFormatter NOTICE_TIME = DateTimeFormatter
            .ofPattern("yyyy년 M월 d일 (E) HH:mm", Locale.KOREAN)
            .withZone(ZoneId.of("Asia/Seoul"));

    private static final String NOTICE_TITLE = "상담 일정 안내";

    // notification_deliveries.failure_reason이 VARCHAR(500)이다.
    private static final int MAX_FAILURE_REASON_LENGTH = 500;

    private final ExamSubmissionService examSubmissionService;
    private final FollowUpCaseRepository caseRepository;
    private final FollowUpConsultationRepository consultationRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationDeliveryRepository deliveryRepository;
    private final NotificationDispatcher dispatcher;
    private final SelfHandlingPolicy selfHandlingPolicy;

    public FollowUpConsultationService(ExamSubmissionService examSubmissionService,
            FollowUpCaseRepository caseRepository, FollowUpConsultationRepository consultationRepository,
            NotificationRepository notificationRepository, NotificationDeliveryRepository deliveryRepository,
            NotificationDispatcher dispatcher,
            SelfHandlingPolicy selfHandlingPolicy) {
        this.examSubmissionService = examSubmissionService;
        this.caseRepository = caseRepository;
        this.consultationRepository = consultationRepository;
        this.notificationRepository = notificationRepository;
        this.deliveryRepository = deliveryRepository;
        this.dispatcher = dispatcher;
        this.selfHandlingPolicy = selfHandlingPolicy;
    }

    /**
     * 상담 일정 등록. 검사 순서: 건 확인(404) → 처리할 수 없는 본인 건(403) → 관리 중인지(409).
     * 건 행을 잠그므로 등록하는 순간에 건이 닫히지 않는다. 알림 발송이 실패해도 상담은 남기고 FAILED를 기록한다.
     */
    @Transactional
    public ConsultationCreateResponse create(AuthenticatedAccount principal, Long caseId,
            ConsultationCreateRequest request) {
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        FollowUpCase followUpCase = caseRepository.findInCompanyForUpdate(caseId, viewer.companyId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        selfHandlingPolicy.requireAllowed(viewer, followUpCase.getEmployee().getId());
        if (followUpCase.getStatus() != FollowUpStatus.IN_PROGRESS) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "안내를 보낸 관리 중인 건에만 상담을 등록할 수 있습니다.");
        }

        FollowUpConsultation consultation = consultationRepository.save(new FollowUpConsultation(caseId,
                request.scheduledAt().atOffset(ZoneOffset.UTC).toLocalDateTime().truncatedTo(ChronoUnit.SECONDS),
                request.location().strip(), viewer.accountId()));

        String body = "상담 일정이 등록되었습니다.\n일시: " + NOTICE_TIME.format(request.scheduledAt())
                + "\n장소: " + consultation.getLocation();
        Notification notification = notificationRepository.save(
                Notification.consultationSchedule(caseId, viewer.accountId(), NOTICE_TITLE, body));
        DispatchResult result = dispatcher.dispatch(notification);
        deliveryRepository.save(new NotificationDelivery(notification.getId(), result.status(),
                truncate(result.failureReason())));

        return new ConsultationCreateResponse(consultation.getId(), caseId,
                UtcTimes.toInstant(consultation.getScheduledAt()), consultation.getLocation(), notification.getId(),
                result.status());
    }

    /** 상담 완료·취소. 검사 순서: 완료 메모(400) → 상담 확인(404) → 처리할 수 없는 본인 건(403) → 이미 닫힌 상담(409). */
    @Transactional
    public ConsultationUpdateResponse update(AuthenticatedAccount principal, Long consultationId,
            ConsultationUpdateRequest request) {
        boolean complete = "COMPLETED".equals(request.status());
        if (complete && (request.memo() == null || request.memo().isBlank())) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "상담 메모를 입력해 주세요.");
        }
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        FollowUpConsultation consultation = consultationRepository
                .findInCompanyForUpdate(consultationId, viewer.companyId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        FollowUpCase followUpCase = caseRepository.findInCompany(consultation.getFollowUpCaseId(), viewer.companyId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        selfHandlingPolicy.requireAllowed(viewer, followUpCase.getEmployee().getId());
        if (!consultation.isOpen()) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "이미 완료되었거나 취소된 상담입니다. 새로고침해 주세요.");
        }

        if (complete) {
            consultation.complete(viewer.accountId(), request.memo().strip());
        } else {
            consultation.cancel();
        }
        return new ConsultationUpdateResponse(consultation.getId(), request.status(),
                consultation.getCompletionNote(), UtcTimes.toInstant(consultation.getCompletedAt()),
                UtcTimes.toInstant(consultation.getCanceledAt()));
    }

    private String truncate(String reason) {
        if (reason == null || reason.length() <= MAX_FAILURE_REASON_LENGTH) {
            return reason;
        }
        return reason.substring(0, MAX_FAILURE_REASON_LENGTH);
    }
}
