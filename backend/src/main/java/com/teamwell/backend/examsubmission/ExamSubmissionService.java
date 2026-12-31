package com.teamwell.backend.examsubmission;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.HashMap;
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
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 보건 담당자의 검진 결과 조회(API-HEALTH-001~003).
 * 어느 기업의 자료를 볼지는 요청 값이 아니라 로그인한 계정으로 정한다(BE-23).
 * 다른 기업·퇴사자·없는 결과지는 모두 404로 답해 존재 여부를 알 수 없게 한다.
 */
@Service
public class ExamSubmissionService {

    /** 결과지 제출 기한·검진 연도 기준 시간대 */
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final AccountRepository accountRepository;
    private final ExamSubmissionRepository submissionRepository;
    private final ExamSubmissionJudgmentRepository judgmentRepository;
    private final ExamSubmissionReviewRepository reviewRepository;
    private final ExamResultItemRepository resultItemRepository;
    private final HealthDataAccessLogService accessLogService;
    private final PdfStorage pdfStorage;
    private final SelfHandlingPolicy selfHandlingPolicy;

    public ExamSubmissionService(AccountRepository accountRepository,
            ExamSubmissionRepository submissionRepository,
            ExamSubmissionJudgmentRepository judgmentRepository,
            ExamSubmissionReviewRepository reviewRepository,
            ExamResultItemRepository resultItemRepository,
            HealthDataAccessLogService accessLogService,
            PdfStorage pdfStorage,
            SelfHandlingPolicy selfHandlingPolicy) {
        this.accountRepository = accountRepository;
        this.submissionRepository = submissionRepository;
        this.judgmentRepository = judgmentRepository;
        this.reviewRepository = reviewRepository;
        this.resultItemRepository = resultItemRepository;
        this.accessLogService = accessLogService;
        this.pdfStorage = pdfStorage;
        this.selfHandlingPolicy = selfHandlingPolicy;
    }

    /** 목록 조건. 비어 있는 값은 "조건 없음"이다. */
    public record ListCondition(Integer examYear, ExamType examType, ReviewStatus reviewStatus,
            Boolean needsCheck, String keyword, int page, int size, String sort) {
    }

    /** 원본 PDF 한 건. */
    public record PdfFile(Resource resource, String filename) {
    }

    /** 로그인한 보건 담당자 정보. 사후관리 등 다른 기능도 같은 확인을 쓰도록 공개한다. */
    public record Viewer(Long accountId, Long employeeId, Long companyId) {
    }

    /**
     * 검진 결과 목록(API-HEALTH-001). 목록은 열람 기록을 남기지 않는다.
     * 한 기업·한 연도의 최신 결과지만 읽어 와 상태 계산·필터·정렬·쪽 나누기를 서버 메모리에서 한다.
     * 상태는 DB에 저장하지 않는 계산 값이라 DB에서 바로 거를 수 없기 때문이다.
     */
    @Transactional(readOnly = true)
    public ExamSubmissionPageResponse list(AuthenticatedAccount principal, ListCondition condition) {
        Viewer viewer = viewer(principal);
        int year = condition.examYear() != null ? condition.examYear() : LocalDate.now(SEOUL).getYear();

        List<ExamSubmission> latest = submissionRepository.findLatestByCompanyAndYear(viewer.companyId(), (short) year);
        List<Long> ids = latest.stream().map(ExamSubmission::getId).toList();

        Map<Long, List<JudgmentCode>> judgmentsById = ids.isEmpty() ? Map.of() : judgmentsBySubmission(ids);
        Map<Long, ReviewAction> lastActionById = ids.isEmpty() ? Map.of() : lastActionBySubmission(ids);

        String keyword = condition.keyword() == null ? "" : condition.keyword().trim().toLowerCase(Locale.ROOT);
        List<ExamSubmissionListItemResponse> matched = latest.stream()
                .filter(s -> condition.examType() == null || s.getExamAssignment().getExamType() == condition.examType())
                .filter(s -> keyword.isEmpty() || matchesKeyword(s.getExamAssignment().getEmployee(), keyword))
                .map(s -> toListItem(s, judgmentsById.getOrDefault(s.getId(), List.of()),
                        lastActionById.get(s.getId())))
                .filter(item -> condition.reviewStatus() == null || item.reviewStatus() == condition.reviewStatus())
                .filter(item -> condition.needsCheck() == null || item.needsCheck() == condition.needsCheck())
                .sorted(comparator(condition.sort()))
                .toList();

        int size = condition.size();
        int from = (int) Math.min((long) condition.page() * size, matched.size());
        int to = Math.min(from + size, matched.size());
        int totalPages = (matched.size() + size - 1) / size;
        return new ExamSubmissionPageResponse(matched.subList(from, to), condition.page(), size,
                matched.size(), totalPages);
    }

    /**
     * 검진 결과 상세(API-HEALTH-002). 열람 기록을 먼저 저장하고, 저장에 실패하면 내용도 돌려주지 않는다.
     */
    @Transactional
    public ExamSubmissionDetailResponse getDetail(AuthenticatedAccount principal, Long submissionId,
            String sourceIp) {
        Viewer viewer = viewer(principal);
        ExamSubmission submission = findInCompany(submissionId, viewer);
        Employee employee = submission.getExamAssignment().getEmployee();

        accessLogService.record(viewer.companyId(), viewer.accountId(), employee.getId(), submission.getId(),
                sourceIp, AccessType.VIEW_RESULT);

        ExamAssignment assignment = submission.getExamAssignment();
        ExamSubmission latest = submissionRepository
                .findFirstByExamAssignmentIdOrderBySubmittedAtDescIdDesc(assignment.getId())
                .orElse(submission);
        List<JudgmentCode> judgments = judgmentRepository
                .findByExamSubmissionIdInOrderByIdAsc(List.of(submission.getId())).stream()
                .map(ExamSubmissionJudgment::getJudgmentCode)
                .toList();
        List<ExamSubmissionReview> history = reviewRepository.findHistory(submission.getId());

        // 검진 건의 상태는 가장 나중에 낸 결과지와 그 결과지의 마지막 검수 처리로 정한다.
        ReviewAction latestAction = latest.getId().equals(submission.getId())
                ? lastAction(history)
                : lastActionBySubmission(List.of(latest.getId())).get(latest.getId());
        ReviewStatus reviewStatus = ReviewStatus.of(latest.getExtractionStatus(), latestAction);

        List<ExamSubmissionDetailResponse.ResultItem> items = resultItemRepository
                .findByExamSubmissionIdOrderByIdAsc(submission.getId()).stream()
                .map(item -> new ExamSubmissionDetailResponse.ResultItem(item.getItemCode(), item.getItemName(),
                        item.getNumericValue(), item.getTextValue(), item.getUnit(), item.getReferenceRange()))
                .toList();
        List<ExamSubmissionDetailResponse.ReviewEntry> reviews = history.stream()
                .map(review -> new ExamSubmissionDetailResponse.ReviewEntry(review.getId(), review.getAction(),
                        review.getReason(), reviewerName(review.getReviewerAccount()),
                        review.isExamInfoManuallyEntered(), toInstant(review.getReviewedAt()),
                        isOwnAccount(review.getReviewerAccount(), employee)))
                .toList();
        ExamSubmissionDetailResponse.RejectionNotice rejectionNotice = submissionRepository
                .findLatestRejectionNotice(assignment.getId())
                .map(row -> new ExamSubmissionDetailResponse.RejectionNotice(
                        row.getNotificationId(), row.getDeliveryStatus()))
                .orElse(null);

        return new ExamSubmissionDetailResponse(
                submission.getId(), assignment.getId(),
                new ExamSubmissionDetailResponse.EmployeeSummary(employee.getId(), employee.getEmployeeNo(),
                        employee.getName(), employee.getDepartment()),
                assignment.getExamYear().intValue(), assignment.getExamType(), assignment.getRoundNo().intValue(),
                submission.getExaminedOn(), toInstant(submission.getSubmittedAt()),
                latest.getId().equals(submission.getId()),
                submission.getExtractionStatus(), submission.getExtractionErrorCode(),
                latest.getId().equals(submission.getId()) && needsCheck(submission, judgments, reviewStatus),
                judgments, items, submission.getOverallFinding(),
                reviewStatus, reviews, rejectionNotice, assignment.getAttendanceStatus(),
                submissionRepository.findActiveFollowUpCaseId(assignment.getId()).orElse(null),
                employee.getId().equals(viewer.employeeId()),
                selfHandlingPolicy.isBlocked(viewer, employee.getId()));
    }

    /**
     * 원본 PDF(API-HEALTH-003). 열람 기록(보기/내려받기)을 먼저 저장한 뒤 파일을 읽는다.
     * 기록 저장에 실패하면 파일을 읽지 않는다.
     */
    @Transactional
    public PdfFile getPdf(AuthenticatedAccount principal, Long submissionId, boolean download, String sourceIp) {
        Viewer viewer = viewer(principal);
        ExamSubmission submission = findInCompany(submissionId, viewer);

        accessLogService.record(viewer.companyId(), viewer.accountId(),
                submission.getExamAssignment().getEmployee().getId(), submission.getId(), sourceIp,
                download ? AccessType.DOWNLOAD_PDF : AccessType.VIEW_PDF);

        try {
            return new PdfFile(pdfStorage.load(submission.getPdfStorageKey()), submission.getOriginalFilename());
        } catch (PdfStorageException e) {
            // 내부 경로·저장 방식은 응답에 넣지 않는다. 원인은 예외에 담겨 로그에 남는다.
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "PDF 파일을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.");
        }
    }

    // 로그인한 계정이 재직 중인 보건 담당자인지 확인하고, 회사는 계정에서 찾는다(요청 값은 쓰지 않는다).
    public Viewer viewer(AuthenticatedAccount principal) {
        Account account = accountRepository.findById(principal.accountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
        Employee employee = account.getEmployee();
        if (account.getRole() != AccountRole.HEALTH_MANAGER || employee == null || !employee.isActive()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return new Viewer(account.getId(), employee.getId(), employee.getCompany().getId());
    }

    ExamSubmission findInCompany(Long submissionId, Viewer viewer) {
        return submissionRepository.findInCompany(submissionId, viewer.companyId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    private Map<Long, List<JudgmentCode>> judgmentsBySubmission(List<Long> ids) {
        return judgmentRepository.findByExamSubmissionIdInOrderByIdAsc(ids).stream()
                .collect(Collectors.groupingBy(j -> j.getExamSubmission().getId(),
                        Collectors.mapping(ExamSubmissionJudgment::getJudgmentCode, Collectors.toList())));
    }

    // 결과지마다 가장 나중에 한 검수 처리. 이력이 없는 결과지는 맵에 없다.
    private Map<Long, ReviewAction> lastActionBySubmission(List<Long> ids) {
        Map<Long, ReviewAction> lastAction = new HashMap<>();
        for (ExamSubmissionReview review : reviewRepository.findByExamSubmissionIdInOrderByIdAsc(ids)) {
            lastAction.put(review.getExamSubmission().getId(), review.getAction());   // id 순이라 마지막 값이 남는다
        }
        return lastAction;
    }

    private ReviewAction lastAction(List<ExamSubmissionReview> history) {
        return history.isEmpty() ? null : history.get(history.size() - 1).getAction();
    }

    private ExamSubmissionListItemResponse toListItem(ExamSubmission submission, List<JudgmentCode> judgments,
            ReviewAction lastAction) {
        ExamAssignment assignment = submission.getExamAssignment();
        Employee employee = assignment.getEmployee();
        ReviewStatus reviewStatus = ReviewStatus.of(submission.getExtractionStatus(), lastAction);
        return new ExamSubmissionListItemResponse(
                submission.getId(), assignment.getId(), employee.getId(), employee.getEmployeeNo(),
                employee.getName(), employee.getDepartment(), assignment.getExamYear().intValue(),
                assignment.getExamType(), assignment.getRoundNo().intValue(), toInstant(submission.getSubmittedAt()),
                reviewStatus, needsCheck(submission, judgments, reviewStatus), judgments);
    }

    /**
     * 화면에 "추출 확인 필요"를 표시할지. 확인 대기인 결과지에서만 표시한다.
     * 승인·반려한 건은 담당자가 이미 확인했으므로 표시하지 않는다.
     * 목록·상세·대시보드가 같은 기준을 쓰도록 공개한다.
     */
    public boolean needsCheck(ExamSubmission submission, List<JudgmentCode> judgments, ReviewStatus reviewStatus) {
        return reviewStatus == ReviewStatus.PENDING_REVIEW && needsCheck(submission, judgments);
    }

    /**
     * 읽은 값에 확인할 것이 있는지. 추출이 끝난 뒤 검진일이 없거나 판정이 0건이거나, 추출이 실패했거나,
     * 이름 확인 코드(NAME_NOT_FOUND, NAME_MISMATCH)가 있으면 true.
     * 아직 추출 중인 결과지는 값이 비어 있는 게 당연하므로 false다.
     */
    public boolean needsCheck(ExamSubmission submission, List<JudgmentCode> judgments) {
        if (!submission.getExtractionStatus().isFinished()) {
            return false;
        }
        return submission.getExtractionStatus() == ExtractionStatus.FAILED
                || submission.getExtractionErrorCode() != null
                || submission.getExaminedOn() == null
                || judgments.isEmpty();
    }

    private boolean matchesKeyword(Employee employee, String keyword) {
        return employee.getName().toLowerCase(Locale.ROOT).contains(keyword)
                || employee.getEmployeeNo().toLowerCase(Locale.ROOT).contains(keyword);
    }

    // sort 예: "submittedAt,desc", "employeeName". 허용 값은 컨트롤러에서 이미 검사했다.
    // 방향을 안 적으면 제출 시각은 최신순(내림차순), 이름은 가나다순(오름차순)이다.
    private Comparator<ExamSubmissionListItemResponse> comparator(String sort) {
        String[] parts = (sort == null || sort.isBlank() ? "submittedAt,desc" : sort).split(",");
        boolean byName = "employeeName".equals(parts[0]);
        boolean ascending = parts.length > 1 ? "asc".equalsIgnoreCase(parts[1]) : byName;
        Comparator<ExamSubmissionListItemResponse> comparator = byName
                ? Comparator.comparing(ExamSubmissionListItemResponse::employeeName)
                : Comparator.comparing(ExamSubmissionListItemResponse::submittedAt);
        if (!ascending) {
            comparator = comparator.reversed();
        }
        return comparator.thenComparing(ExamSubmissionListItemResponse::submissionId);
    }

    private String reviewerName(Account reviewer) {
        return reviewer.getEmployee() == null ? null : reviewer.getEmployee().getName();
    }

    private boolean isOwnAccount(Account account, Employee employee) {
        return account.getEmployee() != null && account.getEmployee().getId().equals(employee.getId());
    }

    // DB의 DATETIME은 MySQL 서버 시각(UTC)으로 저장되므로 UTC로 보고 변환한다.
    private Instant toInstant(LocalDateTime value) {
        return value.toInstant(ZoneOffset.UTC);
    }
}
