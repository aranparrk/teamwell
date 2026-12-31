package com.teamwell.backend.followupdraft;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.accesslog.AccessType;
import com.teamwell.backend.accesslog.HealthDataAccessLogService;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.examsubmission.ExamResultItemRepository;
import com.teamwell.backend.examsubmission.ExamSubmission;
import com.teamwell.backend.examsubmission.ExamSubmissionJudgment;
import com.teamwell.backend.examsubmission.ExamSubmissionJudgmentRepository;
import com.teamwell.backend.examsubmission.ExamSubmissionService;
import com.teamwell.backend.examsubmission.SelfHandlingPolicy;
import com.teamwell.backend.examsubmission.JudgmentCode;
import com.teamwell.backend.followup.FollowUpCase;
import com.teamwell.backend.followup.FollowUpCaseRepository;
import com.teamwell.backend.followup.FollowUpStatus;
import com.teamwell.backend.followup.UtcTimes;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 보건 담당자의 안내 초안 생성·목록·상세·저장(API-HEALTH-011~014).
 * 어느 기업의 자료를 볼지는 요청 값이 아니라 로그인한 계정으로 정한다(BE-23).
 * 다른 기업·퇴사자·없는 건은 모두 404로 답해 존재 여부를 알 수 없게 한다.
 */
@Service
public class FollowUpDraftService {

    private static final Logger log = LoggerFactory.getLogger(FollowUpDraftService.class);

    /** AI 서비스가 초안을 만들 때까지 기다리는 최대 시간(이슈 #118, HEALTH 명세 API-HEALTH-011). */
    static final Duration AI_TIMEOUT = Duration.ofSeconds(60);

    private final ExamSubmissionService examSubmissionService;
    private final FollowUpCaseRepository caseRepository;
    private final FollowUpDraftRepository draftRepository;
    private final FollowUpDraftReader reader;
    private final ExamSubmissionJudgmentRepository judgmentRepository;
    private final ExamResultItemRepository resultItemRepository;
    private final AccountRepository accountRepository;
    private final HealthDataAccessLogService accessLogService;
    private final DraftGenerator draftGenerator;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;
    private final SelfHandlingPolicy selfHandlingPolicy;

    public FollowUpDraftService(ExamSubmissionService examSubmissionService, FollowUpCaseRepository caseRepository,
            FollowUpDraftRepository draftRepository, FollowUpDraftReader reader,
            ExamSubmissionJudgmentRepository judgmentRepository, ExamResultItemRepository resultItemRepository,
            AccountRepository accountRepository, HealthDataAccessLogService accessLogService,
            DraftGenerator draftGenerator, TransactionTemplate transactionTemplate, ObjectMapper objectMapper,
            SelfHandlingPolicy selfHandlingPolicy) {
        this.examSubmissionService = examSubmissionService;
        this.caseRepository = caseRepository;
        this.draftRepository = draftRepository;
        this.reader = reader;
        this.judgmentRepository = judgmentRepository;
        this.resultItemRepository = resultItemRepository;
        this.accountRepository = accountRepository;
        this.accessLogService = accessLogService;
        this.draftGenerator = draftGenerator;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
        this.selfHandlingPolicy = selfHandlingPolicy;
    }

    /** 초안을 만들기 위해 읽어 둔 값. 담당자 정보는 저장 단계에서 건과 권한을 다시 확인할 때 쓴다. */
    private record Prepared(ExamSubmissionService.Viewer viewer, DraftGenerationRequest request) {
    }

    /**
     * AI 안내 초안 생성(API-HEALTH-011). 읽기 → AI 호출 → 저장을 서로 다른 트랜잭션으로 나눈다.
     * AI 응답을 최대 60초 기다리는 동안 DB 연결을 붙잡고 있지 않기 위해서다.
     * AI가 실패하거나 시간 안에 답하지 않으면 아무것도 저장하지 않고 503으로 답한다.
     * 건강정보가 담긴 AI 요청·응답 내용은 로그에 남기지 않는다(COM-08).
     */
    public FollowUpDraftCreateResponse create(AuthenticatedAccount principal, Long caseId) {
        Prepared prepared = transactionTemplate.execute(status -> prepare(principal, caseId));

        DraftGenerationResult result;
        try {
            result = draftGenerator.generate(prepared.request(), AI_TIMEOUT);
        } catch (DraftGenerationException e) {
            // 예외 메시지와 원인은 기록하지 않는다. AI 요청·응답 내용이 섞여 있을 수 있기 때문이다.
            log.warn("AI 안내 초안 생성에 실패했습니다. 종류: {}", e.getClass().getSimpleName());
            throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE,
                    "AI 안내문 초안을 만들지 못했습니다. 잠시 후 다시 시도해 주세요.");
        }
        if (result == null || result.generatedBody() == null || result.generatedBody().isBlank()) {
            log.warn("AI 서비스가 안내문 없이 응답했습니다.");
            throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE,
                    "AI 안내문 초안을 만들지 못했습니다. 잠시 후 다시 시도해 주세요.");
        }

        return transactionTemplate.execute(status -> save(prepared.viewer(), caseId, result));
    }

    private Prepared prepare(AuthenticatedAccount principal, Long caseId) {
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        FollowUpCase followUpCase = findCase(caseId, viewer.companyId());
        selfHandlingPolicy.requireAllowed(viewer, followUpCase.getEmployee().getId());
        checkOpen(followUpCase);
        ExamSubmission submission = followUpCase.getExamSubmission();

        List<JudgmentCode> judgments = judgmentRepository
                .findByExamSubmissionIdInOrderByIdAsc(List.of(submission.getId())).stream()
                .map(ExamSubmissionJudgment::getJudgmentCode).toList();
        List<DraftGenerationRequest.Item> items = resultItemRepository
                .findByExamSubmissionIdOrderByIdAsc(submission.getId()).stream()
                .map(item -> new DraftGenerationRequest.Item(item.getItemCode(), item.getItemName(),
                        item.getNumericValue(), item.getTextValue(), item.getUnit(), item.getReferenceRange()))
                .toList();
        return new Prepared(viewer, new DraftGenerationRequest(judgments, items));
    }

    private FollowUpDraftCreateResponse save(ExamSubmissionService.Viewer viewer, Long caseId,
            DraftGenerationResult result) {
        // AI를 기다리는 동안 건이 완료·취소되거나 다른 담당자가 생겼을 수 있어 저장 직전에 다시 확인한다.
        FollowUpCase followUpCase = findCase(caseId, viewer.companyId());
        selfHandlingPolicy.requireAllowed(viewer, followUpCase.getEmployee().getId());
        checkOpen(followUpCase);
        String references = isMissing(result.sourceReferences()) ? null : result.sourceReferences().toString();
        FollowUpDraft draft = draftRepository.saveAndFlush(
                FollowUpDraft.generated(followUpCase, result.aiSummary(), result.generatedBody(), references));
        return new FollowUpDraftCreateResponse(draft.getId(), draft.getAiSummary(), draft.getGeneratedBody(),
                isMissing(result.sourceReferences()) ? null : result.sourceReferences(),
                UtcTimes.toInstant(draft.getCreatedAt()));
    }

    /** 직접 작성 안내문 만들기 결과. created가 false면 이미 있던 안 보낸 안내문이다. */
    public record ManualDraft(Long draftId, boolean created) {
    }

    /**
     * AI 없이 직접 쓰는 안내문을 만든다. 검사 순서: 건 확인(404) → 처리할 수 없는 본인 건(403) → 건 상태(409) → 판정 없음(409).
     * 안 보낸 직접 작성 안내문이 있으면 새로 만들지 않고 그것을 돌려준다. 건 행을 잠그므로 동시에 눌러도 하나만 생긴다.
     * READ_COMMITTED라야 잠금을 기다린 쪽이 앞 요청이 방금 저장한 안내문을 볼 수 있다.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ManualDraft createManual(AuthenticatedAccount principal, Long caseId) {
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        FollowUpCase followUpCase = caseRepository.findInCompanyForUpdate(caseId, viewer.companyId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        selfHandlingPolicy.requireAllowed(viewer, followUpCase.getEmployee().getId());
        checkOpen(followUpCase);

        Optional<Long> existing = reader.findUnsentManualDraftId(caseId);
        if (existing.isPresent()) {
            return new ManualDraft(existing.get(), false);
        }
        List<JudgmentCode> judgments = judgmentRepository
                .findByExamSubmissionIdInOrderByIdAsc(List.of(followUpCase.getExamSubmission().getId())).stream()
                .map(ExamSubmissionJudgment::getJudgmentCode).toList();
        if (judgments.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "판정이 없어 안내문을 만들 수 없습니다.");
        }
        FollowUpDraft draft = draftRepository.saveAndFlush(
                FollowUpDraft.manual(followUpCase, GuidanceBodyAssembler.assemble(judgments)));
        return new ManualDraft(draft.getId(), true);
    }

    /** 안내 초안 목록(API-HEALTH-012). 목록은 열람 기록을 남기지 않는다. */
    @Transactional(readOnly = true)
    public FollowUpDraftPageResponse list(AuthenticatedAccount principal, boolean unsent, Long caseId, int page,
            int size) {
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        FollowUpDraftReader.Page found = reader.list(viewer.companyId(), unsent, caseId, page, size);
        return new FollowUpDraftPageResponse(found.items(), page, size, found.totalCount(),
                (int) ((found.totalCount() + size - 1) / size));
    }

    /**
     * 안내 초안 상세(API-HEALTH-013). 열람 기록(근거 결과지의 VIEW_RESULT)을 먼저 저장하고,
     * 저장에 실패하면 내용도 돌려주지 않는다.
     */
    @Transactional
    public FollowUpDraftDetailResponse getDetail(AuthenticatedAccount principal, Long draftId, String sourceIp) {
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        FollowUpDraft draft = draftRepository.findInCompany(draftId, viewer.companyId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        FollowUpCase followUpCase = draft.getFollowUpCase();
        Employee employee = followUpCase.getEmployee();
        ExamSubmission submission = followUpCase.getExamSubmission();

        accessLogService.record(viewer.companyId(), viewer.accountId(), employee.getId(), submission.getId(),
                sourceIp, AccessType.VIEW_RESULT);

        List<JudgmentCode> judgments = judgmentRepository
                .findByExamSubmissionIdInOrderByIdAsc(List.of(submission.getId())).stream()
                .map(ExamSubmissionJudgment::getJudgmentCode).toList();
        String reviewedByName = draft.getReviewedBy() == null || draft.getReviewedBy().getEmployee() == null
                ? null : draft.getReviewedBy().getEmployee().getName();
        return new FollowUpDraftDetailResponse(draft.getId(), followUpCase.getId(), employee.getName(),
                followUpCase.getStatus().name(), judgments, submission.getOverallFinding(), draft.getAiSummary(),
                draft.getGeneratedBody(), draft.getEditedBody(), parseReferences(draft.getSourceReferences()),
                UtcTimes.toInstant(draft.getReviewedAt()), reviewedByName, reader.isSent(draft.getId()),
                employee.getId().equals(viewer.employeeId()),
                selfHandlingPolicy.isBlocked(viewer, employee.getId()), draft.getSource());
    }

    /**
     * 안내 초안 저장·검토 완료(API-HEALTH-014). 검사 순서: 없거나 다른 기업이면 404 → 처리할 수 없는 본인 건이면 403 → 보낸 칸이 없으면 400
     * → 이미 발송했거나 완료·취소된 건이면 409. AI 원본은 바꾸지 않는다.
     * 검토 완료 뒤 본문이 실제로 바뀌면 같은 요청에서 다시 검토 완료하지 않는 한 검토 완료가 풀린다.
     */
    @Transactional
    public FollowUpDraftUpdateResponse update(AuthenticatedAccount principal, Long draftId,
            FollowUpDraftUpdateRequest request) {
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        FollowUpDraft draft = draftRepository.findInCompany(draftId, viewer.companyId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        selfHandlingPolicy.requireAllowed(viewer, draft.getFollowUpCase().getEmployee().getId());
        if (!request.isEditedBodyProvided() && request.getReviewCompleted() == null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "수정할 안내문이나 검토 완료 여부를 보내 주세요.");
        }
        if (draft.getFollowUpCase().getStatus() != FollowUpStatus.PENDING
                && draft.getFollowUpCase().getStatus() != FollowUpStatus.IN_PROGRESS) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "이미 완료되었거나 취소된 사후관리 건의 초안은 고칠 수 없습니다.");
        }
        if (reader.isSent(draft.getId())) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "이미 발송한 초안은 고칠 수 없습니다. 새 초안을 만들어 주세요.");
        }

        if (request.isEditedBodyProvided()) {
            String newBody = request.getEditedBody();
            if (!Objects.equals(draft.getEditedBody(), newBody)) {
                draft.changeEditedBody(newBody);
                draft.releaseReview();
            }
        }
        if (request.getReviewCompleted() != null) {
            if (request.getReviewCompleted()) {
                draft.completeReview(accountRepository.getReferenceById(viewer.accountId()));
            } else {
                draft.releaseReview();
            }
        }
        return new FollowUpDraftUpdateResponse(draft.getId(), draft.getEditedBody(),
                UtcTimes.toInstant(draft.getReviewedAt()));
    }

    private FollowUpCase findCase(Long caseId, Long companyId) {
        return caseRepository.findInCompany(caseId, companyId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    private void checkOpen(FollowUpCase followUpCase) {
        if (followUpCase.getStatus() != FollowUpStatus.PENDING
                && followUpCase.getStatus() != FollowUpStatus.IN_PROGRESS) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "이미 완료되었거나 취소된 사후관리 건입니다.");
        }
    }

    private boolean isMissing(JsonNode node) {
        return node == null || node.isNull() || node.isMissingNode();
    }

    private JsonNode parseReferences(String json) {
        return json == null ? null : objectMapper.readTree(json);
    }
}
