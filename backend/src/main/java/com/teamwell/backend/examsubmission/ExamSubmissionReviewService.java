package com.teamwell.backend.examsubmission;

import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.teamwell.backend.account.AccountRepository;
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
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 보건 담당자의 결과지 승인·반려·승인 취소(API-HEALTH-004).
 * 예전 검수 기록은 고치지 않고 새 기록을 한 줄 더 쌓는다. 어느 기업 자료인지는 로그인 계정으로 정한다(BE-23).
 */
@Service
public class ExamSubmissionReviewService {

    private static final String REJECTION_TITLE = "검진 결과지가 반려되었어요";

    private final ExamSubmissionService examSubmissionService;
    private final AccountRepository accountRepository;
    private final ExamSubmissionRepository submissionRepository;
    private final ExamSubmissionReviewRepository reviewRepository;
    private final ExamSubmissionJudgmentRepository judgmentRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationDeliveryRepository deliveryRepository;
    private final NotificationDispatcher dispatcher;

    private final SelfHandlingPolicy selfHandlingPolicy;

    @PersistenceContext
    private EntityManager entityManager;

    public ExamSubmissionReviewService(ExamSubmissionService examSubmissionService,
            AccountRepository accountRepository,
            ExamSubmissionRepository submissionRepository,
            ExamSubmissionReviewRepository reviewRepository,
            ExamSubmissionJudgmentRepository judgmentRepository,
            NotificationRepository notificationRepository,
            NotificationDeliveryRepository deliveryRepository,
            NotificationDispatcher dispatcher,
            SelfHandlingPolicy selfHandlingPolicy) {
        this.examSubmissionService = examSubmissionService;
        this.accountRepository = accountRepository;
        this.submissionRepository = submissionRepository;
        this.reviewRepository = reviewRepository;
        this.judgmentRepository = judgmentRepository;
        this.notificationRepository = notificationRepository;
        this.deliveryRepository = deliveryRepository;
        this.dispatcher = dispatcher;
        this.selfHandlingPolicy = selfHandlingPolicy;
    }

    /**
     * 결과지에 승인·반려·승인 취소 중 하나를 검수 이력으로 추가한다.
     * 확인 순서: 없거나 다른 기업이면 404, 처리할 수 없는 본인 결과지면 403, 입력 모양이 틀리면 400, 상태가 안 맞으면 409.
     *
     * @throws BusinessException RESOURCE_NOT_FOUND, FORBIDDEN, VALIDATION_FAILED, INVALID_STATE
     */
    @Transactional
    public ExamSubmissionReviewResponse review(AuthenticatedAccount principal, Long submissionId,
            ExamSubmissionReviewRequest request) {
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        ExamSubmission submission = examSubmissionService.findInCompany(submissionId, viewer);
        // 다른 담당자가 있으면 자기 건강정보를 스스로 검수하지 않는다(HEALTH 명세 2.1, 이슈 #203).
        selfHandlingPolicy.requireAllowed(viewer, submission.getExamAssignment().getEmployee().getId());

        ReviewAction action = request.action();
        String reason = checkRequestShape(request);
        checkState(submission, action);

        boolean manuallyEntered = action == ReviewAction.APPROVED && applyEnteredValues(submission, request);

        ExamSubmissionReview review = reviewRepository.saveAndFlush(new ExamSubmissionReview(
                submission, accountRepository.getReferenceById(viewer.accountId()), action,
                action == ReviewAction.APPROVED ? null : reason, manuallyEntered));
        // reviewed_at은 DB가 채우는 값이라 저장 뒤에 다시 읽어 온다.
        entityManager.refresh(review);

        Long notificationId = null;
        DeliveryStatus deliveryStatus = null;
        if (action == ReviewAction.REJECTED) {
            Notification notification = notificationRepository.save(Notification.examRejected(
                    submission.getExamAssignment().getId(), viewer.accountId(), REJECTION_TITLE, reason));
            DispatchResult result = dispatcher.dispatch(notification);
            deliveryRepository.save(new NotificationDelivery(notification.getId(), result.status(),
                    result.failureReason()));
            notificationId = notification.getId();
            deliveryStatus = result.status();
        }

        ReviewStatus reviewStatus = ReviewStatus.of(submission.getExtractionStatus(), action);
        return new ExamSubmissionReviewResponse(review.getId(), submission.getId(), action, reviewStatus,
                review.getReviewedAt().toInstant(ZoneOffset.UTC), notificationId, deliveryStatus);
    }

    /** 처리 종류에 따라 사유·직접 입력 값이 맞는지 보고, 저장할 사유(앞뒤 공백 제거)를 돌려준다. */
    private String checkRequestShape(ExamSubmissionReviewRequest request) {
        String reason = request.reason() == null ? null : request.reason().strip();
        if (request.action() != ReviewAction.APPROVED) {
            if (reason == null || reason.isEmpty()) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, "사유를 입력해 주세요.");
            }
            if (request.examinedOn() != null || request.judgments() != null) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                        "검진일과 판정은 승인할 때만 직접 입력할 수 있습니다.");
            }
        }
        return reason;
    }

    private void checkState(ExamSubmission submission, ReviewAction action) {
        ExamSubmission latest = submissionRepository
                .findFirstByExamAssignmentIdOrderBySubmittedAtDescIdDesc(submission.getExamAssignment().getId())
                .orElse(submission);
        if (!latest.getId().equals(submission.getId())) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "이 검진 건의 최신 결과지가 아닙니다. 화면을 새로고침해 주세요.");
        }

        ReviewAction lastAction = reviewRepository.findFirstByExamSubmissionIdOrderByIdDesc(submission.getId())
                .map(ExamSubmissionReview::getAction)
                .orElse(null);
        ReviewStatus status = ReviewStatus.of(submission.getExtractionStatus(), lastAction);

        if (action == ReviewAction.APPROVAL_REVOKED) {
            if (status != ReviewStatus.APPROVED) {
                throw new BusinessException(ErrorCode.INVALID_STATE, "승인된 결과지만 승인을 취소할 수 있습니다.");
            }
            if (submissionRepository.findActiveFollowUpCaseId(submission.getExamAssignment().getId()).isPresent()) {
                // 사후관리가 시작된 결과지를 되돌리면 안내·발송 기록과 어긋난다.
                throw new BusinessException(ErrorCode.INVALID_STATE, "사후관리 대상으로 지정된 결과지는 승인을 취소할 수 없습니다.");
            }
        } else if (status != ReviewStatus.PENDING_REVIEW) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "검수 대기 상태의 결과지만 승인·반려할 수 있습니다. 화면을 새로고침해 주세요.");
        }
    }

    /**
     * 승인할 때 검진일·판정을 요청 값으로 저장한다. 요청에 없는 값은 지금 값을 그대로 둔다.
     * 빈 판정 목록은 보내지 않은 것과 같다. 저장한 뒤에도 값이 비어 있으면 승인할 수 없다.
     *
     * @return 사람이 입력해 실제로 바뀐 값이 하나라도 있으면 true
     */
    private boolean applyEnteredValues(ExamSubmission submission, ExamSubmissionReviewRequest request) {
        List<ExamSubmissionJudgment> saved = judgmentRepository
                .findByExamSubmissionIdInOrderByIdAsc(List.of(submission.getId()));
        Set<JudgmentCode> savedCodes = saved.stream().map(ExamSubmissionJudgment::getJudgmentCode)
                .collect(Collectors.toSet());
        Set<JudgmentCode> enteredCodes = request.judgments() == null
                ? Set.of() : Set.copyOf(request.judgments());

        if (submission.getExaminedOn() == null && request.examinedOn() == null) {
            throw new BusinessException(ErrorCode.INVALID_STATE,
                    "검진일을 읽지 못했습니다. 원본을 보고 입력하거나 반려해 주세요.");
        }
        if (savedCodes.isEmpty() && enteredCodes.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_STATE,
                    "판정을 읽지 못했습니다. 원본을 보고 입력하거나 반려해 주세요.");
        }

        boolean dateChanged = request.examinedOn() != null
                && !request.examinedOn().equals(submission.getExaminedOn());
        if (dateChanged) {
            submission.changeExaminedOn(request.examinedOn());
        }
        boolean judgmentsChanged = !enteredCodes.isEmpty() && !enteredCodes.equals(savedCodes);
        if (judgmentsChanged) {
            // 모두 지우고 다시 넣으면 중복 금지 제약에 걸릴 수 있어 달라진 것만 지우고 넣는다.
            judgmentRepository.deleteAll(saved.stream()
                    .filter(judgment -> !enteredCodes.contains(judgment.getJudgmentCode()))
                    .toList());
            request.judgments().stream().distinct()
                    .filter(code -> !savedCodes.contains(code))
                    .forEach(code -> judgmentRepository.save(new ExamSubmissionJudgment(submission, code)));
        }
        return dateChanged || judgmentsChanged;
    }
}
