package com.teamwell.backend.employee;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 내 명부 정보 응답(API-EMP-015).
 * 이메일·이름·휴대전화·기업 이름은 내 정보(API-AUTH-007)가 이미 주므로 여기서는 뺀다.
 */
public record MyProfileResponse(
        @Schema(description = "사번", example = "E0001")
        String employeeNo,

        @Schema(description = "사내 이메일", example = "employee@example.com", nullable = true)
        String workEmail,

        @Schema(description = "생년월일", example = "1995-01-01", nullable = true)
        LocalDate birthDate,

        @Schema(description = "성별. MALE, FEMALE", example = "MALE", nullable = true)
        Gender gender,

        @Schema(description = "부서", example = "개발팀", nullable = true)
        String department,

        @Schema(description = "직급", example = "사원", nullable = true)
        String jobTitle,

        @Schema(description = "입사일", example = "2024-03-04", nullable = true)
        LocalDate joinedOn) {

    static MyProfileResponse from(Employee employee) {
        return new MyProfileResponse(employee.getEmployeeNo(), employee.getWorkEmail(), employee.getBirthDate(),
                employee.getGender(), employee.getDepartment(), employee.getJobTitle(), employee.getJoinedOn());
    }
}
