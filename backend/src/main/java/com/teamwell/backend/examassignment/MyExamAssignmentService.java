package com.teamwell.backend.examassignment;

import java.time.LocalDate;
import java.time.ZoneId;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.examsubmission.AttendanceStatus;
import com.teamwell.backend.examsubmission.ExamAssignment;
import com.teamwell.backend.examsubmission.ExamType;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 임직원 본인의 검진 일정 조회와 검진일 신고(API-EMP-002~004).
 * 누구의 일정을 볼지는 요청 값이 아니라 로그인한 계정으로 정한다(BE-23).
 */
@Service
public class MyExamAssignmentService {

    // 서버는 UTC로 돌아서, 한국의 "오늘"을 기준으로 봐야 오전에 신고한 당일 검진일이 미래로 막히지 않는다.
    private static final ZoneId SERVICE_ZONE = ZoneId.of("Asia/Seoul");

    private final AccountRepository accountRepository;
    private final ExamAssignmentRepository examAssignmentRepository;
    private final boolean photoSubmissionEnabled;

    public MyExamAssignmentService(AccountRepository accountRepository,
            ExamAssignmentRepository examAssignmentRepository,
            @Value("${teamwell.exam-submission.photo-enabled}") boolean photoSubmissionEnabled) {
        this.accountRepository = accountRepository;
        this.examAssignmentRepository = examAssignmentRepository;
        this.photoSubmissionEnabled = photoSubmissionEnabled;
    }

    /** 목록 조건. examYear, examType, attendanceStatus가 null이면 "조건 없음"이다. */
    public record ListCondition(Integer examYear, ExamType examType, AttendanceStatus attendanceStatus,
            int page, int size, String sort) {
    }

    /** 내 검진 일정 목록(API-EMP-002). 일정이 없으면 빈 목록을 준다. */
    @Transactional(readOnly = true)
    public MyExamAssignmentPageResponse list(AuthenticatedAccount principal, ListCondition condition) {
        Long employeeId = currentEmployeeId(principal);
        // 연도 범위는 컨트롤러에서 이미 검사해 short로 줄여도 값이 바뀌지 않는다.
        Short examYear = condition.examYear() == null ? null : condition.examYear().shortValue();

        Page<ExamAssignment> found = examAssignmentRepository.findByEmployee(employeeId, examYear,
                condition.examType(), condition.attendanceStatus(),
                PageRequest.of(condition.page(), condition.size(), toSort(condition.sort())));
        return new MyExamAssignmentPageResponse(
                found.getContent().stream().map(MyExamAssignmentListItemResponse::from).toList(),
                condition.page(), condition.size(), found.getTotalElements(), found.getTotalPages());
    }

    /**
     * 내 검진 일정 상세(API-EMP-003).
     *
     * @throws BusinessException 404 RESOURCE_NOT_FOUND: 없는 일정이거나 다른 사람의 일정(구분하지 않음)
     */
    @Transactional(readOnly = true)
    public MyExamAssignmentDetailResponse getDetail(AuthenticatedAccount principal, Long assignmentId) {
        return examAssignmentRepository.findByIdAndEmployeeId(assignmentId, currentEmployeeId(principal))
                .map(assignment -> MyExamAssignmentDetailResponse.from(assignment, photoSubmissionEnabled))
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    /**
     * 검진일 신고(API-EMP-004). 수검 확인 대기로만 바꾸고, 완료 확정은 인사 담당자가 한다.
     * 확인 대기 중에 다시 신고하면 날짜만 바뀐다.
     *
     * @throws BusinessException AUTH_REQUIRED, FORBIDDEN, VALIDATION_FAILED(미래 날짜),
     *         RESOURCE_NOT_FOUND(없거나 다른 사람의 일정), INVALID_STATE(이미 완료·제외된 일정)
     */
    @Transactional
    public ReportedDateUpdateResponse reportExamDate(AuthenticatedAccount principal, Long assignmentId,
            LocalDate examinedOn) {
        Long employeeId = currentEmployeeId(principal);
        if (examinedOn.isAfter(LocalDate.now(SERVICE_ZONE))) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "검진일은 오늘이나 지난 날짜로 입력해 주세요.");
        }
        if (examAssignmentRepository.reportExamDate(assignmentId, employeeId, examinedOn) == 0) {
            throw examAssignmentRepository.findByIdAndEmployeeId(assignmentId, employeeId).isPresent()
                    ? new BusinessException(ErrorCode.INVALID_STATE,
                            "이미 수검 완료되었거나 검진 대상에서 제외된 일정이라 검진일을 신고할 수 없습니다.")
                    : new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        return new ReportedDateUpdateResponse(assignmentId, examinedOn, AttendanceStatus.PENDING_CONFIRMATION);
    }

    // 역할은 보지 않는다. 인사·보건 담당자도 소속 임직원으로서 본인 일정을 본다.
    // 운영자와 소속이 끝난 계정은 현재 소속이 없으므로 막는다.
    private Long currentEmployeeId(AuthenticatedAccount principal) {
        Account account = accountRepository.findById(principal.accountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
        Employee employee = account.getEmployee();
        if (employee == null || !employee.isActive()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return employee.getId();
    }

    // sort 예: "dueOn,desc". 허용 값은 컨트롤러에서 이미 검사했다. 방향을 안 적으면 내림차순이다.
    // 값이 같은 일정은 id로 순서를 고정해야 페이지를 넘길 때 겹치거나 빠지지 않는다.
    private Sort toSort(String sort) {
        String[] parts = sort.split(",");
        Sort.Direction direction = parts.length > 1 ? Sort.Direction.fromString(parts[1]) : Sort.Direction.DESC;
        return Sort.by(direction, parts[0]).and(Sort.by(Sort.Direction.DESC, "id"));
    }
}
