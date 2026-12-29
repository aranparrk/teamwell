package com.teamwell.backend.employee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.company.Company;
import com.teamwell.backend.examassignment.ExamAssignmentRepository;
import com.teamwell.backend.examsubmission.AttendanceStatus;
import com.teamwell.backend.examsubmission.ExamAssignment;
import com.teamwell.backend.examsubmission.ExamType;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import com.teamwell.backend.examsubmission.ExamType;

class EmployeeServiceTest {

    private static final Long ACCOUNT_ID = 1L;
    private static final Long COMPANY_ID = 10L;
    private static final Long EMPLOYEE_ID = 20L;

    private AccountRepository accountRepository;
    private EmployeeRepository employeeRepository;
    private ExamAssignmentRepository examAssignmentRepository;
    private EmployeeService employeeService;
    private AuthenticatedAccount principal;
    private Company company;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        employeeRepository = mock(EmployeeRepository.class);
        examAssignmentRepository = mock(ExamAssignmentRepository.class);
        employeeService = new EmployeeService(accountRepository, employeeRepository, examAssignmentRepository);

        company = mock(Company.class);
        when(company.getId()).thenReturn(COMPANY_ID);

        Employee managerEmployee = mock(Employee.class);
        when(managerEmployee.getCompany()).thenReturn(company);
        when(managerEmployee.isActive()).thenReturn(true);

        Account managerAccount = mock(Account.class);
        when(managerAccount.getRole()).thenReturn(AccountRole.COMPANY_ADMIN);
        when(managerAccount.getEmployee()).thenReturn(managerEmployee);
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(managerAccount));

        principal = new AuthenticatedAccount(ACCOUNT_ID, 2L, AccountRole.COMPANY_ADMIN);
    }

    @Test
    @DisplayName("UT-BE-CORP-001 임직원 등록은 올해 정기검진 대상을 미수검 상태와 마감일 없음으로 만든다")
    void registerCreatesCurrentYearRegularAssignment() {
        EmployeeProfileRequest request = request("E0001");
        when(employeeRepository.findByCompanyIdAndEmployeeNoAndEndedAtIsNull(COMPANY_ID, "E0001"))
                .thenReturn(Optional.empty());
        when(employeeRepository.saveAndFlush(any(Employee.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        EmployeeResponse response = employeeService.register(principal, request);

        assertThat(response.employeeNo()).isEqualTo("E0001");
        assertThat(response.registered()).isFalse();
        assertThat(response.accountId()).isNull();
        assertThat(response.role()).isNull();
        assertThat(response.phoneNumber()).isEqualTo("01012345678");
        assertThat(response.attendanceStatus()).isEqualTo(AttendanceStatus.NOT_EXAMINED);

        ArgumentCaptor<ExamAssignment> assignmentCaptor = ArgumentCaptor.forClass(ExamAssignment.class);
        verify(examAssignmentRepository).save(assignmentCaptor.capture());
        ExamAssignment assignment = assignmentCaptor.getValue();
        assertThat(assignment.getExamYear()).isEqualTo((short) LocalDate.now(ZoneId.of("Asia/Seoul")).getYear());
        assertThat(assignment.getExamType()).isEqualTo(ExamType.REGULAR);
        assertThat(assignment.getRoundNo()).isEqualTo((short) 1);
        assertThat(assignment.getAttendanceStatus()).isEqualTo(AttendanceStatus.NOT_EXAMINED);
        assertThat(assignment.getDueOn()).isNull();
    }

    @Test
    @DisplayName("UT-BE-CORP-002 같은 기업에 현재 등록된 사번으로 다시 등록하면 중복 오류를 반환한다")
    void registerRejectsDuplicateEmployeeNumber() {
        EmployeeProfileRequest request = request("E0001");
        when(employeeRepository.findByCompanyIdAndEmployeeNoAndEndedAtIsNull(COMPANY_ID, "E0001"))
                .thenReturn(Optional.of(mock(Employee.class)));

        assertThatThrownBy(() -> employeeService.register(principal, request))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.DUPLICATE_RESOURCE);
        verify(employeeRepository, never()).saveAndFlush(any(Employee.class));
        verify(examAssignmentRepository, never()).save(any(ExamAssignment.class));
    }

    @Test
    @DisplayName("UT-BE-CORP-003 동시 등록으로 DB에서 중복된 사번이 발견돼도 409 오류를 반환한다")
    void registerMapsConcurrentDuplicateToConflict() {
        EmployeeProfileRequest request = request("E0001");
        when(employeeRepository.findByCompanyIdAndEmployeeNoAndEndedAtIsNull(COMPANY_ID, "E0001"))
                .thenReturn(Optional.empty());
        when(employeeRepository.saveAndFlush(any(Employee.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate employee number"));

        assertThatThrownBy(() -> employeeService.register(principal, request))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.DUPLICATE_RESOURCE);
        verify(examAssignmentRepository, never()).save(any(ExamAssignment.class));
    }

    @Test
    @DisplayName("UT-BE-CORP-004 다른 기업의 임직원 상세 요청은 찾을 수 없음 오류를 반환한다")
    void detailHidesEmployeeFromOtherCompany() {
        when(employeeRepository.findByIdAndCompanyId(EMPLOYEE_ID, COMPANY_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> employeeService.getDetail(principal, EMPLOYEE_ID))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    @DisplayName("UT-BE-CORP-005 부분 수정은 입력한 항목만 반영하고 기존 필수값은 유지한다")
    void patchUpdatesOnlyProvidedFields() {
        Employee employee = mock(Employee.class);
        when(employee.getId()).thenReturn(EMPLOYEE_ID);
        when(employee.getEmployeeNo()).thenReturn("E0001");
        when(employee.getName()).thenReturn("기존 이름");
        when(employee.getPhoneNumber()).thenReturn("010-1111-2222");
        when(employee.getWorkEmail()).thenReturn("old@teamwell.test");
        when(employee.getBirthDate()).thenReturn(LocalDate.of(1990, 1, 15));
        when(employee.getGender()).thenReturn(Gender.FEMALE);
        when(employee.getDepartment()).thenReturn("인사팀");
        when(employee.getJobTitle()).thenReturn("사원");
        when(employee.getJoinedOn()).thenReturn(LocalDate.of(2020, 3, 2));
        when(employeeRepository.findByIdAndCompanyId(EMPLOYEE_ID, COMPANY_ID)).thenReturn(Optional.of(employee));
        when(accountRepository.findAllByEmployeeIdIn(List.of(EMPLOYEE_ID))).thenReturn(List.of());

        EmployeeProfilePatchRequest request = new EmployeeProfilePatchRequest(
                null, "변경 이름", "010-7777-8888", null, null, null, null, null, null);

        EmployeeResponse response = employeeService.update(principal, EMPLOYEE_ID, request);

        verify(employee).updateProfile(
                "E0001", "변경 이름", "01077778888", "old@teamwell.test",
                LocalDate.of(1990, 1, 15), Gender.FEMALE, "인사팀", "사원", LocalDate.of(2020, 3, 2));
        assertThat(response.registered()).isFalse();
    }

    @Test
    @DisplayName("UT-BE-CORP-006 빈 부분 수정 요청은 필수값을 지우지 않고 400 오류를 반환한다")
    void patchRejectsEmptyRequest() {
        EmployeeProfilePatchRequest request = new EmployeeProfilePatchRequest(
                null, null, null, null, null, null, null, null, null);
        when(employeeRepository.findByIdAndCompanyId(EMPLOYEE_ID, COMPANY_ID))
                .thenReturn(Optional.of(mock(Employee.class)));

        assertThatThrownBy(() -> employeeService.update(principal, EMPLOYEE_ID, request))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
        verify(employeeRepository).findByIdAndCompanyId(EMPLOYEE_ID, COMPANY_ID);
    }

    @Test
    @DisplayName("UT-BE-CORP-007 기업 인사 담당자가 아닌 계정은 임직원 명단에 접근할 수 없다")
    void rejectsNonCompanyAdmin() {
        AuthenticatedAccount healthManager = new AuthenticatedAccount(ACCOUNT_ID, 2L, AccountRole.HEALTH_MANAGER);

        assertThatThrownBy(() -> employeeService.list(healthManager, null, null, null, 0, 10))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);
        verify(accountRepository, never()).findById(ACCOUNT_ID);
    }

    @Test
    @DisplayName("UT-BE-CORP-008 임직원 목록은 검색 조건과 계정 가입 정보 및 재직 상태를 반환한다")
    void listReturnsSearchResultsWithAccountInformation() {
        Employee employee = mock(Employee.class);
        when(employee.getId()).thenReturn(EMPLOYEE_ID);
        when(employee.getEmployeeNo()).thenReturn("E0001");
        when(employee.getName()).thenReturn("테스트 사용자");
        when(employee.isActive()).thenReturn(true);
        when(employeeRepository.searchByCompanyId(COMPANY_ID, "테스트", true, null,
                (short) LocalDate.now(ZoneId.of("Asia/Seoul")).getYear(), ExamType.REGULAR,
                PageRequest.of(0, 10, org.springframework.data.domain.Sort.by("employeeNo").ascending()
                        .and(org.springframework.data.domain.Sort.by("id").ascending()))))
                .thenReturn(new PageImpl<>(List.of(employee)));

        Account employeeAccount = mock(Account.class);
        when(employeeAccount.getId()).thenReturn(30L);
        when(employeeAccount.getEmployee()).thenReturn(employee);
        when(employeeAccount.getRole()).thenReturn(AccountRole.EMPLOYEE);
        when(accountRepository.findAllByEmployeeIdIn(List.of(EMPLOYEE_ID))).thenReturn(List.of(employeeAccount));

        EmployeePageResponse page = employeeService.list(principal, " 테스트 ", EmploymentStatus.ACTIVE,
                null, 0, 10);
        List<EmployeeResponse> responses = page.items();

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).registered()).isTrue();
        assertThat(responses.get(0).accountId()).isEqualTo(30L);
        assertThat(responses.get(0).role()).isEqualTo(AccountRole.EMPLOYEE);
        assertThat(responses.get(0).employmentStatus()).isEqualTo(EmploymentStatus.ACTIVE);
        assertThat(page.totalCount()).isEqualTo(1);
    }

    private EmployeeProfileRequest request(String employeeNo) {
        return new EmployeeProfileRequest(
                employeeNo,
                "테스트 사용자",
                "010-1234-5678",
                "employee@teamwell.test",
                LocalDate.of(1990, 1, 15),
                Gender.FEMALE,
                "인사팀",
                "대리",
                LocalDate.of(2020, 3, 2));
    }
}
