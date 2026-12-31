package com.teamwell.backend.examassignment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.company.Company;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.employee.EmployeeRepository;
import com.teamwell.backend.examsubmission.AttendanceStatus;
import com.teamwell.backend.examsubmission.ExamAssignment;
import com.teamwell.backend.examsubmission.ExamSubmissionRepository;
import com.teamwell.backend.examsubmission.ExamSubmissionReviewRepository;
import com.teamwell.backend.examsubmission.ExamType;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CorpExamAssignmentServiceTest {

    private static final Long COMPANY_ID = 40L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final AuthenticatedAccount PRINCIPAL =
            new AuthenticatedAccount(10L, 20L, AccountRole.COMPANY_ADMIN);

    private final AccountRepository accountRepository = mock(AccountRepository.class);
    private final EmployeeRepository employeeRepository = mock(EmployeeRepository.class);
    private final CorpExamAssignmentRepository assignmentRepository = mock(CorpExamAssignmentRepository.class);
    private final ExamSubmissionRepository submissionRepository = mock(ExamSubmissionRepository.class);
    private final ExamSubmissionReviewRepository reviewRepository = mock(ExamSubmissionReviewRepository.class);
    private final CorpExamAssignmentService service = new CorpExamAssignmentService(accountRepository,
            employeeRepository, assignmentRepository, submissionRepository, reviewRepository);

    private Employee employeeOne;
    private Employee employeeTwo;

    @BeforeEach
    void setUp() {
        Account account = mock(Account.class);
        Employee adminEmployee = mock(Employee.class);
        Company company = mock(Company.class);
        when(accountRepository.findById(10L)).thenReturn(Optional.of(account));
        when(account.getRole()).thenReturn(AccountRole.COMPANY_ADMIN);
        when(account.getEmployee()).thenReturn(adminEmployee);
        when(adminEmployee.isActive()).thenReturn(true);
        when(adminEmployee.getCompany()).thenReturn(company);
        when(company.getId()).thenReturn(COMPANY_ID);

        employeeOne = mock(Employee.class);
        when(employeeOne.getId()).thenReturn(1L);
        when(employeeOne.getEmployeeNo()).thenReturn("E0001");
        when(employeeOne.getName()).thenReturn("홍길동");
        when(employeeOne.getDepartment()).thenReturn("인사팀");
        when(employeeOne.getJobTitle()).thenReturn("대리");
        employeeTwo = mock(Employee.class);
        when(employeeTwo.getId()).thenReturn(2L);
        when(employeeTwo.getEmployeeNo()).thenReturn("E0002");
        when(employeeTwo.getName()).thenReturn("김영희");
        when(employeeTwo.getDepartment()).thenReturn("개발팀");
        when(employeeTwo.getJobTitle()).thenReturn("사원");
    }

    @Test
    @DisplayName("UT-BE-CORP-017 올해 재직 임직원에게 정기검진 대상을 지정한다")
    void assignsMissingRegularTargets() {
        short year = 2027;
        ExamAssignment existing = mock(ExamAssignment.class);
        when(existing.getEmployee()).thenReturn(employeeOne);
        when(employeeRepository.findAllForRegularAssignment(COMPANY_ID, List.of(1L, 2L)))
                .thenReturn(List.of(employeeOne, employeeTwo));
        when(assignmentRepository.findRegularForEmployees(COMPANY_ID, year, ExamType.REGULAR, List.of(1L, 2L)))
                .thenReturn(List.of(existing));

        LocalDate dueOn = LocalDate.of(2027, 12, 31);
        CorpExamAssignmentTargetResponse response = service.assignRegular(PRINCIPAL,
                new CorpExamAssignmentCreateRequest((int) year, dueOn, List.of(1L, 2L)));

        assertThat(response).isEqualTo(new CorpExamAssignmentTargetResponse(2, 1, 1, year));
        verify(assignmentRepository).save(org.mockito.ArgumentMatchers.argThat(
                assignment -> assignment.getEmployee() == employeeTwo
                        && assignment.getExamYear() == year
                        && assignment.getExamType() == ExamType.REGULAR
                        && assignment.getRoundNo() == 1
                        && dueOn.equals(assignment.getDueOn())
                        && assignment.getAttendanceStatus() == AttendanceStatus.NOT_EXAMINED));
    }

    @Test
    @DisplayName("UT-BE-CORP-018 검진 대상 목록을 부서·직급·수검 상태로 필터링한다")
    void filtersRegularTargetList() {
        ExamAssignment assignment = assignment(employeeOne, 71L, AttendanceStatus.NOT_EXAMINED);
        short year = (short) LocalDate.now(SEOUL).getYear();
        when(assignmentRepository.searchRegularByCompany(COMPANY_ID, year, ExamType.REGULAR, "E0001"))
                .thenReturn(List.of(assignment));
        when(assignment.getExamYear()).thenReturn(year);
        when(submissionRepository.findLatestByAssignmentIds(List.of(71L))).thenReturn(List.of());

        CorpExamAssignmentPageResponse response = service.list(PRINCIPAL, (int) year, " E0001 ", "인사팀", "대리",
                AttendanceStatus.NOT_EXAMINED, null, 0, 20);
        CorpExamAssignmentPageResponse empty = service.list(PRINCIPAL, (int) year, "E0001", "개발팀", null,
                AttendanceStatus.NOT_EXAMINED, CorpExamReviewStatus.APPROVED, 0, 20);

        assertThat(response.items()).hasSize(1);
        assertThat(response.items().getFirst().pdfSubmitted()).isFalse();
        assertThat(response.items().getFirst().reviewStatus()).isEqualTo(CorpExamReviewStatus.NOT_SUBMITTED);
        assertThat(response.items().getFirst().examYear()).isEqualTo(year);
        assertThat(response.totalCount()).isEqualTo(1);
        assertThat(empty.items()).isEmpty();
        assertThat(empty.totalCount()).isZero();
    }

    @Test
    @DisplayName("UT-BE-CORP-019 같은 기업 정기검진 대상의 직원별 마감일을 변경한다")
    void changesDueDate() {
        LocalDate dueOn = LocalDate.of(2027, 12, 31);
        ExamAssignment assignment = ExamAssignment.createRegular(employeeOne,
                (short) LocalDate.now(SEOUL).getYear());
        when(assignmentRepository.findRegularForUpdate(71L, COMPANY_ID, ExamType.REGULAR))
                .thenReturn(Optional.of(assignment));
        when(submissionRepository.findFirstByExamAssignmentIdOrderBySubmittedAtDescIdDesc(71L))
                .thenReturn(Optional.empty());

        CorpExamAssignmentListItemResponse response = service.changeDueDate(PRINCIPAL, 71L, dueOn);

        assertThat(response.dueOn()).isEqualTo(dueOn);
        assertThat(response.pdfSubmitted()).isFalse();
        assertThat(assignment.getDueOn()).isEqualTo(dueOn);
    }

    @Test
    @DisplayName("UT-BE-CORP-020 다른 기업의 검진 대상은 찾을 수 없도록 404를 반환한다")
    void hidesAssignmentOutsideCompany() {
        when(assignmentRepository.findRegularForUpdate(999L, COMPANY_ID, ExamType.REGULAR))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.changeDueDate(PRINCIPAL, 999L, LocalDate.of(2027, 12, 31)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
        verify(submissionRepository, never()).findFirstByExamAssignmentIdOrderBySubmittedAtDescIdDesc(999L);
    }

    @Test
    @DisplayName("UT-BE-CORP-076 추가검진 대상의 수검 상태 변경은 409로 거절한다")
    void rejectsAdditionalExamAttendanceConfirmation() {
        ExamAssignment assignment = assignment(employeeOne, 72L, AttendanceStatus.PENDING_CONFIRMATION);
        when(assignment.getExamType()).thenReturn(ExamType.ADDITIONAL);
        when(assignmentRepository.findForAttendanceConfirmation(72L, COMPANY_ID))
                .thenReturn(Optional.of(assignment));

        assertThatThrownBy(() -> service.confirmAttendance(PRINCIPAL, 72L, AttendanceStatus.COMPLETED))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_STATE);
        verify(submissionRepository, never()).findFirstByExamAssignmentIdOrderBySubmittedAtDescIdDesc(72L);
    }

    @Test
    @DisplayName("UT-BE-CORP-078 같은 완료 상태를 다시 확정해도 완료 시각을 바꾸지 않는다")
    void keepsCompletedAtWhenConfirmingSameStatus() {
        LocalDateTime completedAt = LocalDateTime.of(2026, 12, 29, 1, 2, 3);
        ExamAssignment assignment = ExamAssignment.createRegular(employeeOne, (short) 2026);
        assignment.confirmAttendance(AttendanceStatus.COMPLETED, completedAt);
        when(assignmentRepository.findForAttendanceConfirmation(78L, COMPANY_ID))
                .thenReturn(Optional.of(assignment));
        when(submissionRepository.findFirstByExamAssignmentIdOrderBySubmittedAtDescIdDesc(78L))
                .thenReturn(Optional.empty());

        CorpExamAssignmentListItemResponse response =
                service.confirmAttendance(PRINCIPAL, 78L, AttendanceStatus.COMPLETED);

        assertThat(assignment.getAttendanceStatus()).isEqualTo(AttendanceStatus.COMPLETED);
        assertThat(assignment.getCompletedAt()).isEqualTo(completedAt);
        assertThat(response.completedAt()).isEqualTo(completedAt.toInstant(ZoneOffset.UTC));
    }

    @Test
    @DisplayName("UT-BE-CORP-118 공통 마감일을 바꿀 때 제외한 검진 대상은 유지한다")
    void changesCommonDueDateExceptExcludedAssignments() {
        ExamAssignment included = mock(ExamAssignment.class);
        ExamAssignment excluded = mock(ExamAssignment.class);
        when(included.getId()).thenReturn(101L);
        when(excluded.getId()).thenReturn(102L);
        when(assignmentRepository.findRegularForCompanyYearForUpdate(COMPANY_ID, (short) 2027, ExamType.REGULAR))
                .thenReturn(List.of(included, excluded));

        CorpExamAssignmentBulkDueDateResponse response = service.changeDueDateForYear(
                PRINCIPAL, 2027, LocalDate.of(2027, 12, 31),
                List.of(102L));

        assertThat(response).isEqualTo(
                new CorpExamAssignmentBulkDueDateResponse(2027, LocalDate.of(2027, 12, 31), 1));
        verify(included).changeDueOn(LocalDate.of(2027, 12, 31));
        verify(excluded, never()).changeDueOn(org.mockito.ArgumentMatchers.any());
    }

    private ExamAssignment assignment(Employee employee, Long id, AttendanceStatus status) {
        ExamAssignment assignment = mock(ExamAssignment.class);
        when(assignment.getEmployee()).thenReturn(employee);
        when(assignment.getId()).thenReturn(id);
        when(assignment.getAttendanceStatus()).thenReturn(status);
        when(assignment.getExamType()).thenReturn(ExamType.REGULAR);
        when(assignment.getDueOn()).thenReturn(null);
        return assignment;
    }
}
