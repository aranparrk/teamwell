package com.teamwell.backend.examsubmission;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.teamwell.backend.accesslog.AccessType;
import com.teamwell.backend.accesslog.HealthDataAccessLogService;
import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.followup.UtcTimes;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 임직원 본인의 검진 결과 조회(API-EMP-008~010). 가장 나중 검수 처리가 승인인 결과지만 보여 준다.
 * 누구의 결과를 볼지는 요청 값이 아니라 로그인한 계정으로 정한다(BE-23).
 */
@Service
public class MyExamResultService {

    private final AccountRepository accountRepository;
    private final ExamSubmissionRepository submissionRepository;
    private final ExamSubmissionJudgmentRepository judgmentRepository;
    private final ExamResultItemRepository resultItemRepository;
    private final HealthDataAccessLogService accessLogService;

    public MyExamResultService(AccountRepository accountRepository,
            ExamSubmissionRepository submissionRepository,
            ExamSubmissionJudgmentRepository judgmentRepository,
            ExamResultItemRepository resultItemRepository,
            HealthDataAccessLogService accessLogService) {
        this.accountRepository = accountRepository;
        this.submissionRepository = submissionRepository;
        this.judgmentRepository = judgmentRepository;
        this.resultItemRepository = resultItemRepository;
        this.accessLogService = accessLogService;
    }

    /** 목록 조건. examYear와 keyword가 null이면 "조건 없음"이다. */
    public record ListCondition(Integer examYear, String keyword, int page, int size, String sort) {
    }

    /** 이전 직장 목록 조건. keyword(회사명 검색어)가 null이면 "조건 없음"이다. */
    public record PreviousListCondition(String keyword, int page, int size, String sort) {
    }

    /**
     * 현재 소속에서 승인된 내 검진 결과 목록(API-EMP-008). 없으면 빈 목록을 준다. 목록은 열람 기록을 남기지 않는다.
     *
     * @throws BusinessException AUTH_REQUIRED, FORBIDDEN(현재 소속 없음)
     */
    @Transactional(readOnly = true)
    public MyExamResultPageResponse list(AuthenticatedAccount principal, ListCondition condition) {
        Long employeeId = currentEmployeeAccount(principal).getEmployee().getId();
        // 연도 범위는 컨트롤러에서 이미 검사해 short로 줄여도 값이 바뀌지 않는다.
        Short examYear = condition.examYear() == null ? null : condition.examYear().shortValue();
        String keyword = condition.keyword() == null ? "" : condition.keyword().strip();

        Page<ExamSubmission> found = submissionRepository.findApprovedByEmployee(employeeId, examYear, keyword,
                PageRequest.of(condition.page(), condition.size(), toSort(condition.sort())));
        Map<Long, List<JudgmentCode>> judgmentsById = findJudgments(found.getContent());
        return new MyExamResultPageResponse(
                found.getContent().stream()
                        .map(s -> MyExamResultListItemResponse.from(s,
                                judgmentsById.getOrDefault(s.getId(), List.of())))
                        .toList(),
                condition.page(), condition.size(), found.getTotalElements(), found.getTotalPages());
    }

    /**
     * 이전 소속에서 승인된 내 검진 결과 목록(API-EMP-010). 이전 소속이 없으면 빈 목록을 준다.
     * 현재 소속 목록과 달리 보여 줄 결과마다 열람 기록을 먼저 저장하고, 저장에 실패하면 목록도 돌려주지 않는다.
     *
     * @throws BusinessException AUTH_REQUIRED, FORBIDDEN(현재 소속 없음)
     */
    @Transactional
    public MyPreviousExamResultPageResponse listPrevious(AuthenticatedAccount principal,
            PreviousListCondition condition, String sourceIp) {
        Account account = currentEmployeeAccount(principal);
        Map<Long, Instant> endedAtByEmployeeId = submissionRepository.findPreviousAffiliations(account.getId())
                .stream()
                .collect(Collectors.toMap(ExamSubmissionRepository.PreviousAffiliationRow::getEmployeeId,
                        row -> UtcTimes.toInstant(row.getEndedAt())));
        String keyword = condition.keyword() == null ? "" : condition.keyword().strip();

        Page<ExamSubmission> found = submissionRepository.findApprovedByEmployees(endedAtByEmployeeId.keySet(),
                keyword, PageRequest.of(condition.page(), condition.size(), toSort(condition.sort())));
        for (ExamSubmission submission : found.getContent()) {
            recordView(account, submission, sourceIp);
        }
        Map<Long, List<JudgmentCode>> judgmentsById = findJudgments(found.getContent());
        return new MyPreviousExamResultPageResponse(
                found.getContent().stream()
                        .map(s -> {
                            ExamAssignment assignment = s.getExamAssignment();
                            Employee subject = assignment.getEmployee();
                            return new MyPreviousExamResultListItemResponse(s.getId(),
                                    subject.getCompany().getName(), endedAtByEmployeeId.get(subject.getId()),
                                    assignment.getExamYear().intValue(), s.getExaminedOn(),
                                    judgmentsById.getOrDefault(s.getId(), List.of()));
                        })
                        .toList(),
                condition.page(), condition.size(), found.getTotalElements(), found.getTotalPages());
    }

    /**
     * 승인된 내 검진 결과 상세(API-EMP-009). 이전 직장에서 받은 본인 결과도 볼 수 있다.
     * 열람 기록을 먼저 저장하고, 저장에 실패하면 내용도 돌려주지 않는다.
     *
     * @throws BusinessException AUTH_REQUIRED, FORBIDDEN(현재 소속 없음),
     *         RESOURCE_NOT_FOUND(없음·승인 상태 아님·다른 사람 것. 구분하지 않음)
     */
    @Transactional
    public MyExamResultDetailResponse getDetail(AuthenticatedAccount principal, Long submissionId, String sourceIp) {
        Account account = currentEmployeeAccount(principal);
        List<Long> myEmployeeIds = new ArrayList<>(submissionRepository.findPreviousEmployeeIds(account.getId()));
        myEmployeeIds.add(account.getEmployee().getId());

        ExamSubmission submission = submissionRepository.findApprovedByIdAndEmployees(submissionId, myEmployeeIds)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        ExamAssignment assignment = submission.getExamAssignment();
        recordView(account, submission, sourceIp);

        List<JudgmentCode> judgments = judgmentRepository
                .findByExamSubmissionIdInOrderByIdAsc(List.of(submissionId)).stream()
                .map(ExamSubmissionJudgment::getJudgmentCode)
                .toList();
        List<ExamSubmissionDetailResponse.ResultItem> items = resultItemRepository
                .findByExamSubmissionIdOrderByIdAsc(submissionId).stream()
                .map(item -> new ExamSubmissionDetailResponse.ResultItem(item.getItemCode(), item.getItemName(),
                        item.getNumericValue(), item.getTextValue(), item.getUnit(), item.getReferenceRange()))
                .toList();
        return new MyExamResultDetailResponse(submission.getId(), assignment.getExamYear().intValue(),
                assignment.getExamType(), submission.getExaminedOn(), submission.getOverallFinding(), judgments,
                items);
    }

    // 이전 직장 결과는 지금 회사가 아니라 검진받을 때의 회사로 기록한다(EMP 명세 4장).
    private void recordView(Account account, ExamSubmission submission, String sourceIp) {
        Employee subject = submission.getExamAssignment().getEmployee();
        accessLogService.record(subject.getCompany().getId(), account.getId(), subject.getId(), submission.getId(),
                sourceIp, AccessType.VIEW_RESULT);
    }

    // 결과지 여러 장의 판정을 한 번에 가져와 제출 ID별로 묶는다. 판정이 없는 결과지는 들어 있지 않다.
    private Map<Long, List<JudgmentCode>> findJudgments(List<ExamSubmission> submissions) {
        return judgmentRepository
                .findByExamSubmissionIdInOrderByIdAsc(submissions.stream().map(ExamSubmission::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(judgment -> judgment.getExamSubmission().getId(),
                        Collectors.mapping(ExamSubmissionJudgment::getJudgmentCode, Collectors.toList())));
    }

    // 역할은 보지 않는다. 인사·보건 담당자도 소속 임직원으로서 본인 결과를 본다.
    private Account currentEmployeeAccount(AuthenticatedAccount principal) {
        Account account = accountRepository.findById(principal.accountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
        Employee employee = account.getEmployee();
        if (employee == null || !employee.isActive()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return account;
    }

    // sort 예: "examinedOn,desc". 허용 값은 컨트롤러에서 이미 검사했다. 방향을 안 적으면 내림차순이다.
    // 값이 같은 결과는 id로 순서를 고정해야 페이지를 넘길 때 겹치거나 빠지지 않는다.
    private Sort toSort(String sort) {
        String[] parts = sort.split(",");
        Sort.Direction direction = parts.length > 1 ? Sort.Direction.fromString(parts[1]) : Sort.Direction.DESC;
        String property = "examYear".equals(parts[0]) ? "examAssignment.examYear" : parts[0];
        return Sort.by(direction, property).and(Sort.by(Sort.Direction.DESC, "id"));
    }
}
