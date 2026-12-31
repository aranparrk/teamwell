package com.teamwell.backend.employee;

import java.time.LocalDate;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.examsubmission.AttendanceStatus;

import io.swagger.v3.oas.annotations.media.Schema;

/** 인사 담당자에게 반환하는 임직원 명부 항목. */
public record EmployeeResponse(

        @Schema(description = "임직원 ID", example = "1")
        Long employeeId,

        @Schema(description = "사번", example = "E0001")
        String employeeNo,

        @Schema(description = "임직원 이름", example = "홍길동")
        String name,

        @Schema(description = "휴대전화 번호", example = "010-1234-5678")
        String phoneNumber,

        @Schema(description = "사내 이메일", example = "employee@teamwell.test")
        String workEmail,

        @Schema(description = "생년월일", example = "1990-01-15")
        LocalDate birthDate,

        @Schema(description = "성별", example = "FEMALE")
        Gender gender,

        @Schema(description = "부서", example = "인사팀")
        String department,

        @Schema(description = "직급", example = "대리")
        String jobTitle,

        @Schema(description = "입사일", example = "2020-03-02")
        LocalDate joinedOn,

        @Schema(description = "고용 상태 (ACTIVE: 재직, RESIGNED: 퇴사)", example = "ACTIVE")
        EmploymentStatus employmentStatus,

        @Schema(description = "임직원 회원가입 여부", example = "true")
        boolean registered,

        @Schema(description = "연결된 계정 ID. 미가입이면 null", example = "12", nullable = true)
        Long accountId,

        @Schema(description = "연결된 계정 권한. 미가입이면 null", example = "EMPLOYEE", nullable = true)
        AccountRole role,

        @Schema(description = "당해 정기검진 수검 상태", example = "NOT_EXAMINED", nullable = true)
        AttendanceStatus attendanceStatus) {

    static EmployeeResponse from(Employee employee, Account account, AttendanceStatus attendanceStatus) {
        return new EmployeeResponse(
                employee.getId(),
                employee.getEmployeeNo(),
                employee.getName(),
                employee.getPhoneNumber(),
                employee.getWorkEmail(),
                employee.getBirthDate(),
                employee.getGender(),
                employee.getDepartment(),
                employee.getJobTitle(),
                employee.getJoinedOn(),
                employee.isActive() ? EmploymentStatus.ACTIVE : EmploymentStatus.RESIGNED,
                account != null,
                account == null ? null : account.getId(),
                account == null ? null : account.getRole(),
                attendanceStatus);
    }
}
