package com.teamwell.backend.examassignment;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.employee.EmployeeRepository;
import com.teamwell.backend.examsubmission.AttendanceStatus;
import com.teamwell.backend.examsubmission.ExamAssignment;
import com.teamwell.backend.examsubmission.ExamSubmission;
import com.teamwell.backend.examsubmission.ExamSubmissionRepository;
import com.teamwell.backend.examsubmission.ExamSubmissionReviewRepository;
import com.teamwell.backend.examsubmission.ExamType;
import com.teamwell.backend.examsubmission.ReviewAction;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CorpExamAssignmentService {

    private static final Logger log = LoggerFactory.getLogger(CorpExamAssignmentService.class);
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private final AccountRepository accountRepository;
    private final EmployeeRepository employeeRepository;
    private final CorpExamAssignmentRepository assignmentRepository;
    private final ExamSubmissionRepository submissionRepository;
    private final ExamSubmissionReviewRepository reviewRepository;

    public CorpExamAssignmentService(AccountRepository accountRepository, EmployeeRepository employeeRepository,
            CorpExamAssignmentRepository assignmentRepository, ExamSubmissionRepository submissionRepository,
            ExamSubmissionReviewRepository reviewRepository) {
        this.accountRepository = accountRepository;
        this.employeeRepository = employeeRepository;
        this.assignmentRepository = assignmentRepository;
        this.submissionRepository = submissionRepository;
        this.reviewRepository = reviewRepository;
    }

    @Transactional
    public CorpExamAssignmentTargetResponse assignRegular(AuthenticatedAccount principal,
            CorpExamAssignmentCreateRequest request) {
        Long companyId = currentCompanyId(principal);
        short year = request.examYear().shortValue();
        List<Long> ids = List.copyOf(new LinkedHashSet<>(request.employeeIds()));
        List<Employee> employees = employeeRepository.findAllForRegularAssignment(companyId, ids);
        if (employees.size() != ids.size()) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        List<ExamAssignment> found = assignmentRepository.findRegularForEmployees(
                companyId, year, ExamType.REGULAR, ids);
        java.util.Set<Long> assigned = found.stream().map(a -> a.getEmployee().getId()).collect(java.util.stream.Collectors.toSet());
        int created = 0;
        for (Employee employee : employees) {
            if (!assigned.contains(employee.getId())) {
                ExamAssignment assignment = ExamAssignment.createRegular(employee, year);
                assignment.changeDueOn(request.dueOn());
                assignmentRepository.save(assignment);
                created++;
            }
        }
        return new CorpExamAssignmentTargetResponse(ids.size(), created, ids.size() - created, year);
    }

    @Transactional(readOnly = true)
    public CorpExamAssignmentPageResponse list(AuthenticatedAccount principal, Integer examYear, String keyword,
            String department, String jobTitle,
            AttendanceStatus attendanceStatus, CorpExamReviewStatus reviewStatus, int page, int size) {
        List<CorpExamAssignmentListItemResponse> matched = findMatchedAssignments(principal, examYear, keyword,
                department, jobTitle, attendanceStatus, reviewStatus);
        int start = (int) Math.min((long) page * size, matched.size());
        int end = Math.min(start + size, matched.size());
        int totalPages = (int) Math.ceil((double) matched.size() / size);
        return new CorpExamAssignmentPageResponse(matched.subList(start, end), page, size, matched.size(), totalPages);
    }

    @Transactional(readOnly = true)
    public List<CorpExamAssignmentListItemResponse> export(AuthenticatedAccount principal, Integer examYear,
            String keyword, String department, String jobTitle, AttendanceStatus attendanceStatus,
            CorpExamReviewStatus reviewStatus) {
        return findMatchedAssignments(principal, examYear, keyword, department, jobTitle, attendanceStatus,
                reviewStatus);
    }

    @Transactional
    public CorpExamAssignmentBulkDueDateResponse changeDueDateForYear(AuthenticatedAccount principal, int examYear,
            LocalDate dueOn,
            List<Long> excludeAssignmentIds) {
        Long companyId = currentCompanyId(principal);
        short year = (short) examYear;
        List<ExamAssignment> assignments = assignmentRepository.findRegularForCompanyYearForUpdate(
                companyId, year, ExamType.REGULAR);
        java.util.Set<Long> excludedIds = excludeAssignmentIds == null
                ? java.util.Set.of() : new java.util.HashSet<>(excludeAssignmentIds);
        int updatedCount = 0;
        for (ExamAssignment assignment : assignments) {
            if (!excludedIds.contains(assignment.getId())) {
                assignment.changeDueOn(dueOn);
                updatedCount++;
            }
        }
        return new CorpExamAssignmentBulkDueDateResponse(examYear, dueOn, updatedCount);
    }

    private List<CorpExamAssignmentListItemResponse> findMatchedAssignments(AuthenticatedAccount principal,
            Integer examYear, String keyword, String department, String jobTitle, AttendanceStatus attendanceStatus,
            CorpExamReviewStatus reviewStatus) {
        Long companyId = currentCompanyId(principal);
        short year = (short) (examYear == null ? LocalDate.now(SEOUL).getYear() : examYear);
        String normalizedKeyword = hasText(keyword) ? keyword.trim() : null;
        List<ExamAssignment> assignments = assignmentRepository.searchRegularByCompany(
                companyId, year, ExamType.REGULAR, normalizedKeyword);
        List<Long> ids = assignments.stream().map(ExamAssignment::getId).toList();
        Map<Long, ExamSubmission> latestByAssignment = ids.isEmpty() ? Map.of()
                : submissionRepository.findLatestByAssignmentIds(ids).stream()
                        .collect(java.util.stream.Collectors.toMap(
                                submission -> submission.getExamAssignment().getId(), submission -> submission));
        Map<Long, ReviewAction> actions = new HashMap<>();
        List<Long> submissionIds = latestByAssignment.values().stream().map(ExamSubmission::getId).toList();
        if (!submissionIds.isEmpty()) {
            reviewRepository.findByExamSubmissionIdInOrderByIdAsc(submissionIds)
                    .forEach(review -> actions.put(review.getExamSubmission().getId(), review.getAction()));
        }
        List<CorpExamAssignmentListItemResponse> matched = new ArrayList<>();
        for (ExamAssignment assignment : assignments) {
            Employee employee = assignment.getEmployee();
            if (hasText(department) && !department.trim().equals(employee.getDepartment())) continue;
            if (hasText(jobTitle) && !jobTitle.trim().equals(employee.getJobTitle())) continue;
            if (attendanceStatus != null && assignment.getAttendanceStatus() != attendanceStatus) continue;
            ExamSubmission submission = latestByAssignment.get(assignment.getId());
            CorpExamReviewStatus status = CorpExamReviewStatus.from(
                    submission, submission == null ? null : actions.get(submission.getId()));
            if (reviewStatus != null && status != reviewStatus) continue;
            matched.add(CorpExamAssignmentListItemResponse.from(assignment, submission != null, status));
        }
        return matched;
    }

    @Transactional
    public CorpExamAssignmentListItemResponse changeDueDate(AuthenticatedAccount principal, Long assignmentId,
            LocalDate dueOn) {
        Long companyId = currentCompanyId(principal);
        ExamAssignment assignment = assignmentRepository.findRegularForUpdate(assignmentId, companyId, ExamType.REGULAR)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        assignment.changeDueOn(dueOn);
        ExamSubmission submission = submissionRepository
                .findFirstByExamAssignmentIdOrderBySubmittedAtDescIdDesc(assignmentId).orElse(null);
        CorpExamReviewStatus status;
        if (submission != null) {
            ReviewAction action = reviewRepository.findFirstByExamSubmissionIdOrderByIdDesc(submission.getId())
                    .map(review -> review.getAction()).orElse(null);
            status = CorpExamReviewStatus.from(submission, action);
        } else {
            status = CorpExamReviewStatus.NOT_SUBMITTED;
        }
        return CorpExamAssignmentListItemResponse.from(assignment, submission != null, status);
    }

    @Transactional
    public CorpExamAssignmentListItemResponse confirmAttendance(AuthenticatedAccount principal, Long assignmentId,
            AttendanceStatus attendanceStatus) {
        Long companyId = currentCompanyId(principal);
        if (attendanceStatus == AttendanceStatus.PENDING_CONFIRMATION) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED);
        }
        ExamAssignment assignment = assignmentRepository.findForAttendanceConfirmation(assignmentId, companyId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        if (assignment.getExamType() != ExamType.REGULAR) {
            throw new BusinessException(ErrorCode.INVALID_STATE);
        }
        AttendanceStatus previousStatus = assignment.getAttendanceStatus();
        if (previousStatus != attendanceStatus) {
            assignment.confirmAttendance(attendanceStatus, LocalDateTime.now(ZoneOffset.UTC));
        }
        log.info("정기검진 수검 상태 확정: accountId={}, assignmentId={}, previousStatus={}, newStatus={}",
                principal.accountId(), assignmentId, previousStatus, attendanceStatus);
        ExamSubmission submission = submissionRepository
                .findFirstByExamAssignmentIdOrderBySubmittedAtDescIdDesc(assignmentId).orElse(null);
        CorpExamReviewStatus status = CorpExamReviewStatus.NOT_SUBMITTED;
        if (submission != null) {
            ReviewAction action = reviewRepository.findFirstByExamSubmissionIdOrderByIdDesc(submission.getId())
                    .map(review -> review.getAction()).orElse(null);
            status = CorpExamReviewStatus.from(submission, action);
        }
        return CorpExamAssignmentListItemResponse.from(assignment, submission != null, status);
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

    private boolean hasText(String value) { return value != null && !value.isBlank(); }
}
