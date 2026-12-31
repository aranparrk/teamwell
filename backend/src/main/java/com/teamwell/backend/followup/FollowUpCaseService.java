package com.teamwell.backend.followup;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.accesslog.AccessType;
import com.teamwell.backend.accesslog.HealthDataAccessLogService;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.examsubmission.ExamAssignment;
import com.teamwell.backend.examsubmission.ExamResultItemRepository;
import com.teamwell.backend.examsubmission.ExamSubmission;
import com.teamwell.backend.examsubmission.ExamSubmissionDetailResponse;
import com.teamwell.backend.examsubmission.ExamSubmissionJudgment;
import com.teamwell.backend.examsubmission.ExamSubmissionJudgmentRepository;
import com.teamwell.backend.examsubmission.ExamSubmissionRepository;
import com.teamwell.backend.examsubmission.ExamSubmissionReview;
import com.teamwell.backend.examsubmission.ExamSubmissionReviewRepository;
import com.teamwell.backend.examsubmission.ExamSubmissionService;
import com.teamwell.backend.examsubmission.SelfHandlingPolicy;
import com.teamwell.backend.examsubmission.ExamType;
import com.teamwell.backend.examsubmission.JudgmentCode;
import com.teamwell.backend.examsubmission.ReviewStatus;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 보건 담당자의 사후관리 대상 지정·목록·상세(API-HEALTH-007~010).
 * 어느 기업의 자료를 볼지는 요청 값이 아니라 로그인한 계정으로 정한다(BE-23).
 * 다른 기업·퇴사자·없는 건은 모두 404로 답해 존재 여부를 알 수 없게 한다.
 */
@Service
public class FollowUpCaseService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    /** 목록 조건. 비어 있는 값은 "조건 없음"이다. */
    public record ListCondition(FollowUpStatus status, JudgmentCode judgment, Integer examYear, String keyword,
            int page, int size) {
    }

    private final ExamSubmissionService examSubmissionService;
    private final ExamResultStatusLoader statusLoader;
    private final FollowUpCaseRepository caseRepository;
    private final FollowUpCaseReader reader;
    private final AccountRepository accountRepository;
    private final ExamSubmissionRepository submissionRepository;
    private final ExamSubmissionJudgmentRepository judgmentRepository;
    private final ExamSubmissionReviewRepository reviewRepository;
    private final ExamResultItemRepository resultItemRepository;
    private final HealthDataAccessLogService accessLogService;
    private final SelfHandlingPolicy selfHandlingPolicy;

    public FollowUpCaseService(ExamSubmissionService examSubmissionService, ExamResultStatusLoader statusLoader,
            FollowUpCaseRepository caseRepository, FollowUpCaseReader reader, AccountRepository accountRepository,
            ExamSubmissionRepository submissionRepository, ExamSubmissionJudgmentRepository judgmentRepository,
            ExamSubmissionReviewRepository reviewRepository, ExamResultItemRepository resultItemRepository,
            HealthDataAccessLogService accessLogService,
            SelfHandlingPolicy selfHandlingPolicy) {
        this.examSubmissionService = examSubmissionService;
        this.statusLoader = statusLoader;
        this.caseRepository = caseRepository;
        this.reader = reader;
        this.accountRepository = accountRepository;
        this.submissionRepository = submissionRepository;
        this.judgmentRepository = judgmentRepository;
        this.reviewRepository = reviewRepository;
        this.resultItemRepository = resultItemRepository;
        this.accessLogService = accessLogService;
        this.selfHandlingPolicy = selfHandlingPolicy;
    }

    /**
     * 사후관리 대상 지정(API-HEALTH-007). 검사 순서: 담당자 입력(400) → 결과지 확인(404) → 처리할 수 없는 본인 결과지(403)
     * → 정기검진·최신·승인 여부(409 INVALID_STATE) → 이미 대상인지(409 DUPLICATE_RESOURCE).
     * 정기검진만 지정할 수 있다는 규칙은 명세에 없는 규칙이다(추가검진 결과지는 이미 대상인 정기검진 건에 딸려 있다).
     */
    @Transactional
    public FollowUpCaseCreateResponse create(AuthenticatedAccount principal, FollowUpCaseCreateRequest request) {
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        Account designator = accountRepository.findById(viewer.accountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
        Account assignee = resolveAssignee(request.assignedToAccountId(), designator, viewer);

        ExamSubmission submission = submissionRepository.findInCompany(request.submissionId(), viewer.companyId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        ExamAssignment assignment = submission.getExamAssignment();
        selfHandlingPolicy.requireAllowed(viewer, assignment.getEmployee().getId());
        if (assignment.getExamType() != ExamType.REGULAR) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "정기검진 결과지만 사후관리 대상으로 지정할 수 있습니다.");
        }
        ExamSubmission latest = submissionRepository
                .findFirstByExamAssignmentIdOrderBySubmittedAtDescIdDesc(assignment.getId()).orElse(submission);
        if (!latest.getId().equals(submission.getId())) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "최신 결과지가 아니라서 지정할 수 없습니다. 새로고침해 주세요.");
        }
        ReviewStatus reviewStatus = ReviewStatus.of(submission.getExtractionStatus(), reviewRepository
                .findFirstByExamSubmissionIdOrderByIdDesc(submission.getId()).map(ExamSubmissionReview::getAction)
                .orElse(null));
        if (reviewStatus != ReviewStatus.APPROVED) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "승인된 결과지만 사후관리 대상으로 지정할 수 있습니다.");
        }
        if (caseRepository.existsByExamAssignmentIdAndStatusNot(assignment.getId(), FollowUpStatus.CANCELED)) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "이미 사후관리 대상으로 지정된 검진 건입니다.");
        }

        try {
            FollowUpCase saved = caseRepository.saveAndFlush(
                    FollowUpCase.designate(submission, designator, assignee, request.designationReason().trim()));
            return new FollowUpCaseCreateResponse(saved.getId(), saved.getStatus(),
                    UtcTimes.toInstant(saved.getCreatedAt()));
        } catch (DataIntegrityViolationException e) {
            // 두 사람이 동시에 지정하면 DB의 "검진 건당 취소 제외 하나" 제약이 두 번째를 막는다.
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "이미 사후관리 대상으로 지정된 검진 건입니다.");
        }
    }

    /**
     * 관리 완료·지정 취소(API-HEALTH-010). 검사 순서: 건 확인(404) → 처리할 수 없는 본인 건(403) → 건 상태(409).
     * 안내 발송(API-HEALTH-015)과 같은 행 잠금으로 건을 읽으므로, 안내를 보내는 순간에 취소를 눌러도
     * 한 요청씩 차례로 처리되고 나중 요청은 앞 요청이 바꾼 최신 상태를 본다.
     * 이 API는 열람 기록을 남기지 않는다(목록·상세와 달리 건강정보를 내보내지 않는다).
     */
    @Transactional
    public FollowUpCaseCloseResponse close(AuthenticatedAccount principal, Long caseId,
            FollowUpCaseCloseRequest request) {
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        FollowUpCase followUpCase = caseRepository.findInCompanyForUpdate(caseId, viewer.companyId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        selfHandlingPolicy.requireAllowed(viewer, followUpCase.getEmployee().getId());
        String note = request.closureNote() == null || request.closureNote().isBlank()
                ? null : request.closureNote().strip();

        if (request.targetStatus() == FollowUpStatus.COMPLETED) {
            if (followUpCase.getStatus() != FollowUpStatus.IN_PROGRESS) {
                throw new BusinessException(ErrorCode.INVALID_STATE, "관리 중인 건만 관리 완료로 바꿀 수 있습니다. 새로고침해 주세요.");
            }
            followUpCase.complete(note);
        } else {
            if (followUpCase.getStatus() != FollowUpStatus.PENDING) {
                throw new BusinessException(ErrorCode.INVALID_STATE, "안내 전인 건만 지정을 취소할 수 있습니다. 새로고침해 주세요.");
            }
            Account canceler = accountRepository.findById(viewer.accountId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
            followUpCase.cancel(canceler, note);
        }
        return new FollowUpCaseCloseResponse(followUpCase.getId(), followUpCase.getStatus(),
                followUpCase.getClosureReason(), UtcTimes.toInstant(followUpCase.getCompletedAt()),
                UtcTimes.toInstant(followUpCase.getCanceledAt()));
    }

    /**
     * 사후관리 대상 목록(API-HEALTH-008). 목록은 열람 기록을 남기지 않는다.
     * 판정은 결과지에서 가져와 서버 메모리에서 거르고 정렬한다(질환의심 먼저, 지정 시각 최신순).
     */
    @Transactional(readOnly = true)
    public FollowUpCasePageResponse list(AuthenticatedAccount principal, ListCondition condition) {
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        short year = (short) (condition.examYear() != null ? condition.examYear() : LocalDate.now(SEOUL).getYear());

        List<FollowUpCase> cases = caseRepository.findByCompanyAndYear(viewer.companyId(), year);
        List<Long> caseIds = cases.stream().map(FollowUpCase::getId).toList();
        Map<Long, List<JudgmentCode>> judgments = judgmentsBySubmission(
                cases.stream().map(c -> c.getExamSubmission().getId()).toList());
        Map<Long, Instant> lastSent = reader.lastSentAt(caseIds);
        Map<Long, FollowUpCaseReader.AdditionalExamRow> latestAdditional = reader.additionalExams(caseIds).stream()
                .collect(Collectors.toMap(FollowUpCaseReader.AdditionalExamRow::caseId, row -> row,
                        (older, newer) -> newer));   // 차수 순으로 왔으므로 마지막이 최근 추가검진
        Map<Long, ReviewStatus> additionalStatus = statusLoader.reviewStatuses(latestAdditional.values().stream()
                .map(FollowUpCaseReader.AdditionalExamRow::submissionId).filter(id -> id != null).toList());

        FollowUpCasePageResponse.Counts counts = new FollowUpCasePageResponse.Counts(
                count(cases, FollowUpStatus.PENDING), count(cases, FollowUpStatus.IN_PROGRESS),
                count(cases, FollowUpStatus.COMPLETED));

        String keyword = condition.keyword() == null ? "" : condition.keyword().trim().toLowerCase(Locale.ROOT);
        Comparator<FollowUpCase> order = Comparator
                .comparing((FollowUpCase c) -> !FollowUpJudgments.hasSuspected(
                        judgments.getOrDefault(c.getExamSubmission().getId(), List.of())))
                .thenComparing(FollowUpCase::getCreatedAt, Comparator.reverseOrder())
                .thenComparing(FollowUpCase::getId, Comparator.reverseOrder());
        List<FollowUpCaseListItemResponse> matched = cases.stream()
                .filter(c -> condition.status() == null
                        ? c.getStatus() != FollowUpStatus.CANCELED : c.getStatus() == condition.status())
                .filter(c -> condition.judgment() == null || judgments
                        .getOrDefault(c.getExamSubmission().getId(), List.of()).contains(condition.judgment()))
                .filter(c -> keyword.isEmpty() || matchesKeyword(c.getEmployee(), keyword))
                .sorted(order)
                .map(c -> {
                    var additional = latestAdditional.get(c.getId());
                    return new FollowUpCaseListItemResponse(c.getId(), c.getEmployee().getName(),
                            c.getEmployee().getEmployeeNo(), c.getEmployee().getDepartment(),
                            judgments.getOrDefault(c.getExamSubmission().getId(), List.of()), c.getStatus(),
                            c.getClosureReason(), UtcTimes.toInstant(c.getCreatedAt()), lastSent.get(c.getId()),
                            additional == null ? null : additional.dueOn(),
                            additional == null || additional.submissionId() == null
                                    ? null : additionalStatus.get(additional.submissionId()));
                })
                .toList();

        int size = condition.size();
        int from = (int) Math.min((long) condition.page() * size, matched.size());
        int to = Math.min(from + size, matched.size());
        return new FollowUpCasePageResponse(counts, matched.subList(from, to), condition.page(), size,
                matched.size(), (matched.size() + size - 1) / size);
    }

    /**
     * 사후관리 대상 상세(API-HEALTH-009). 열람 기록(근거 결과지의 VIEW_RESULT)을 먼저 저장하고,
     * 저장에 실패하면 내용도 돌려주지 않는다.
     */
    @Transactional
    public FollowUpCaseDetailResponse getDetail(AuthenticatedAccount principal, Long caseId, String sourceIp) {
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        FollowUpCase followUpCase = caseRepository.findInCompany(caseId, viewer.companyId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        Employee employee = followUpCase.getEmployee();
        ExamSubmission submission = followUpCase.getExamSubmission();

        accessLogService.record(viewer.companyId(), viewer.accountId(), employee.getId(), submission.getId(),
                sourceIp, AccessType.VIEW_RESULT);

        List<JudgmentCode> judgments = judgmentsBySubmission(List.of(submission.getId()))
                .getOrDefault(submission.getId(), List.of());
        List<ExamSubmissionDetailResponse.ResultItem> items = resultItemRepository
                .findByExamSubmissionIdOrderByIdAsc(submission.getId()).stream()
                .map(item -> new ExamSubmissionDetailResponse.ResultItem(item.getItemCode(), item.getItemName(),
                        item.getNumericValue(), item.getTextValue(), item.getUnit(), item.getReferenceRange()))
                .toList();

        List<FollowUpCaseReader.AdditionalExamRow> additionalRows = reader.additionalExams(List.of(caseId));
        Map<Long, ReviewStatus> additionalStatus = statusLoader.reviewStatuses(additionalRows.stream()
                .map(FollowUpCaseReader.AdditionalExamRow::submissionId).filter(id -> id != null).toList());
        List<FollowUpCaseDetailResponse.AdditionalExam> additionalExams = additionalRows.stream()
                .map(row -> new FollowUpCaseDetailResponse.AdditionalExam(row.assignmentId(), row.roundNo(),
                        row.dueOn(), row.submissionId(),
                        row.submissionId() == null ? null : additionalStatus.get(row.submissionId())))
                .toList();

        return new FollowUpCaseDetailResponse(
                followUpCase.getId(), submission.getId(), followUpCase.getStatus(),
                followUpCase.getClosureReason(), followUpCase.getClosureNote(), followUpCase.getDesignationReason(),
                UtcTimes.toInstant(followUpCase.getCreatedAt()), UtcTimes.toInstant(followUpCase.getCompletedAt()),
                UtcTimes.toInstant(followUpCase.getCanceledAt()), accountName(followUpCase.getDesignatedBy()),
                accountName(followUpCase.getAssignedTo()),
                new ExamSubmissionDetailResponse.EmployeeSummary(employee.getId(), employee.getEmployeeNo(),
                        employee.getName(), employee.getDepartment()),
                judgments, items, submission.getOverallFinding(), reader.drafts(caseId), reader.guidances(caseId),
                additionalExams, reader.consultations(caseId), reader.checklistItems(caseId),
                employee.getId().equals(viewer.employeeId()),
                selfHandlingPolicy.isBlocked(viewer, employee.getId()), reader.isSelfHandled(caseId));
    }

    // 담당자를 고르지 않으면 지정한 사람이 맡는다. 고른 계정은 같은 기업의 재직 중인 보건 담당자여야 한다.
    private Account resolveAssignee(Long assignedToAccountId, Account designator,
            ExamSubmissionService.Viewer viewer) {
        if (assignedToAccountId == null) {
            return designator;
        }
        return accountRepository.findById(assignedToAccountId)
                .filter(a -> a.getRole() == AccountRole.HEALTH_MANAGER && a.getDisabledAt() == null)
                .filter(a -> a.getEmployee() != null && a.getEmployee().isActive()
                        && a.getEmployee().getCompany().getId().equals(viewer.companyId()))
                .orElseThrow(() -> new BusinessException(ErrorCode.VALIDATION_FAILED,
                        "담당자는 같은 기업의 보건 담당자여야 합니다."));
    }

    private Map<Long, List<JudgmentCode>> judgmentsBySubmission(List<Long> submissionIds) {
        if (submissionIds.isEmpty()) {
            return Map.of();
        }
        return judgmentRepository.findByExamSubmissionIdInOrderByIdAsc(submissionIds).stream()
                .collect(Collectors.groupingBy(j -> j.getExamSubmission().getId(),
                        Collectors.mapping(ExamSubmissionJudgment::getJudgmentCode, Collectors.toList())));
    }

    private long count(List<FollowUpCase> cases, FollowUpStatus status) {
        return cases.stream().filter(c -> c.getStatus() == status).count();
    }

    private boolean matchesKeyword(Employee employee, String keyword) {
        return employee.getName().toLowerCase(Locale.ROOT).contains(keyword)
                || employee.getEmployeeNo().toLowerCase(Locale.ROOT).contains(keyword);
    }

    private String accountName(Account account) {
        return account == null || account.getEmployee() == null ? null : account.getEmployee().getName();
    }
}
