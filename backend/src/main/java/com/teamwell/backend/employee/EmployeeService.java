package com.teamwell.backend.employee;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.company.Company;
import com.teamwell.backend.examassignment.ExamAssignmentRepository;
import com.teamwell.backend.examsubmission.ExamAssignment;
import com.teamwell.backend.examsubmission.AttendanceStatus;
import com.teamwell.backend.examsubmission.ExamType;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 인사 담당자의 기업별 임직원 명부 관리. */
@Service
public class EmployeeService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Seoul");

    private final AccountRepository accountRepository;
    private final EmployeeRepository employeeRepository;
    private final ExamAssignmentRepository examAssignmentRepository;

    public EmployeeService(AccountRepository accountRepository, EmployeeRepository employeeRepository,
            ExamAssignmentRepository examAssignmentRepository) {
        this.accountRepository = accountRepository;
        this.employeeRepository = employeeRepository;
        this.examAssignmentRepository = examAssignmentRepository;
    }

    /** 로그인한 기업의 임직원 명부와 계정 가입 정보를 조회한다. */
    @Transactional(readOnly = true)
    public EmployeePageResponse list(AuthenticatedAccount principal, String keyword,
            EmploymentStatus employmentStatus, AttendanceStatus attendanceStatus, int page, int size) {
        Long companyId = currentCompanyId(principal);
        String normalizedKeyword = keyword == null || keyword.isBlank() ? null : keyword.trim();
        Boolean active = employmentStatus == null ? null : employmentStatus == EmploymentStatus.ACTIVE;
        short examYear = (short) LocalDate.now(BUSINESS_ZONE).getYear();
        Page<Employee> employeePage = employeeRepository.searchByCompanyId(companyId, normalizedKeyword, active,
                attendanceStatus, examYear, ExamType.REGULAR,
                PageRequest.of(page, size, Sort.by("employeeNo").ascending().and(Sort.by("id").ascending())));
        List<Employee> employees = employeePage.getContent();

        List<Long> employeeIds = employees.stream().map(Employee::getId).toList();
        Map<Long, Account> accountsByEmployeeId = employeeIds.isEmpty() ? Map.of()
                : accountRepository.findAllByEmployeeIdIn(employeeIds).stream()
                .collect(Collectors.toMap(account -> account.getEmployee().getId(), Function.identity()));
        Map<Long, AttendanceStatus> attendanceByEmployeeId = attendanceByEmployeeId(employeeIds, examYear);

        List<EmployeeResponse> items = employees.stream()
                .map(employee -> EmployeeResponse.from(employee, accountsByEmployeeId.get(employee.getId()),
                        attendanceByEmployeeId.get(employee.getId())))
                .toList();
        return new EmployeePageResponse(items, employeePage.getNumber(), employeePage.getSize(),
                employeePage.getTotalElements(), employeePage.getTotalPages());
    }

    /** 로그인한 기업의 임직원 상세 정보를 조회한다. */
    @Transactional(readOnly = true)
    public EmployeeResponse getDetail(AuthenticatedAccount principal, Long employeeId) {
        Long companyId = currentCompanyId(principal);
        Employee employee = findEmployee(employeeId, companyId);
        Account account = accountRepository.findAllByEmployeeIdIn(List.of(employeeId)).stream()
                .findFirst()
                .orElse(null);
        return EmployeeResponse.from(employee, account,
                attendanceByEmployeeId(List.of(employeeId), (short) LocalDate.now(BUSINESS_ZONE).getYear())
                        .get(employeeId));
    }

    /** 임직원을 등록하고 해당 연도 정기검진 대상을 함께 만든다. */
    @Transactional
    public EmployeeResponse register(AuthenticatedAccount principal, EmployeeProfileRequest request) {
        Company company = currentCompany(principal);
        if (employeeRepository.findByCompanyIdAndEmployeeNoAndEndedAtIsNull(
                company.getId(), request.employeeNo()).isPresent()) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "이미 등록된 사번입니다.");
        }

        Employee employee;
        try {
            employee = employeeRepository.saveAndFlush(Employee.register(
                    company,
                    request.employeeNo(),
                    request.name(),
                    normalizePhoneNumber(request.phoneNumber()),
                    request.workEmail(),
                    request.birthDate(),
                    request.gender(),
                    request.department(),
                    request.jobTitle(),
                    request.joinedOn()));
        } catch (DataIntegrityViolationException exception) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "이미 등록된 사번입니다.");
        }

        short examYear = (short) LocalDate.now(BUSINESS_ZONE).getYear();
        examAssignmentRepository.save(ExamAssignment.createRegular(employee, examYear));
        return EmployeeResponse.from(employee, null, AttendanceStatus.NOT_EXAMINED);
    }

    @Transactional(readOnly = true)
    public Set<String> findActiveEmployeeNos(AuthenticatedAccount principal, Collection<String> employeeNos) {
        Long companyId = currentCompany(principal).getId();
        if (employeeNos.isEmpty()) {
            return Set.of();
        }
        return Set.copyOf(employeeRepository.findActiveEmployeeNosByCompanyId(companyId, employeeNos));
    }

    public void requireCompanyAdmin(AuthenticatedAccount principal) {
        currentCompany(principal);
    }

    /** 로그인한 기업에 속한 임직원 정보를 수정한다. */
    @Transactional
    public EmployeeResponse update(AuthenticatedAccount principal, Long employeeId,
            EmployeeProfilePatchRequest request) {
        Long companyId = currentCompanyId(principal);
        Employee employee = findEmployee(employeeId, companyId);
        if (request.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "수정할 항목을 하나 이상 입력해 주세요.");
        }
        String employeeNo = request.employeeNo() == null ? employee.getEmployeeNo() : request.employeeNo();
        if (!employee.getEmployeeNo().equals(employeeNo)
                && employeeRepository.existsByCompanyIdAndEmployeeNoAndEndedAtIsNullAndIdNot(
                        companyId, employeeNo, employeeId)) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "이미 등록된 사번입니다.");
        }

        employee.updateProfile(
                employeeNo,
                request.name() == null ? employee.getName() : request.name(),
                request.phoneNumber() == null ? employee.getPhoneNumber() : normalizePhoneNumber(request.phoneNumber()),
                request.workEmail() == null ? employee.getWorkEmail() : request.workEmail(),
                request.birthDate() == null ? employee.getBirthDate() : request.birthDate(),
                request.gender() == null ? employee.getGender() : request.gender(),
                request.department() == null ? employee.getDepartment() : request.department(),
                request.jobTitle() == null ? employee.getJobTitle() : request.jobTitle(),
                request.joinedOn() == null ? employee.getJoinedOn() : request.joinedOn());
        try {
            employeeRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "이미 등록된 사번입니다.");
        }

        Account account = accountRepository.findAllByEmployeeIdIn(List.of(employeeId)).stream()
                .findFirst()
                .orElse(null);
        return EmployeeResponse.from(employee, account,
                attendanceByEmployeeId(List.of(employeeId), (short) LocalDate.now(BUSINESS_ZONE).getYear())
                        .get(employeeId));
    }

    private Map<Long, AttendanceStatus> attendanceByEmployeeId(List<Long> employeeIds, short examYear) {
        if (employeeIds.isEmpty()) {
            return Map.of();
        }
        return examAssignmentRepository.findRegularAssignments(employeeIds, examYear, ExamType.REGULAR).stream()
                .collect(Collectors.toMap(a -> a.getEmployee().getId(), ExamAssignment::getAttendanceStatus));
    }

    private String normalizePhoneNumber(String phoneNumber) {
        return phoneNumber == null ? null : phoneNumber.replaceAll("[^0-9]", "");
    }

    private Employee findEmployee(Long employeeId, Long companyId) {
        return employeeRepository.findByIdAndCompanyId(employeeId, companyId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    private Company currentCompany(AuthenticatedAccount principal) {
        if (principal.role() != AccountRole.COMPANY_ADMIN) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }

        Account account = accountRepository.findById(principal.accountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
        if (account.getRole() != principal.role() || account.getEmployee() == null
                || !account.getEmployee().isActive()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return account.getEmployee().getCompany();
    }

    private Long currentCompanyId(AuthenticatedAccount principal) {
        return currentCompany(principal).getId();
    }
}
