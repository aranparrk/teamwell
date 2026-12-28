package com.teamwell.backend.employee;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 인사 담당자의 임직원 등록·수정 요청. */
public record EmployeeProfileRequest(

        @Schema(description = "사번", example = "E0001")
        @NotBlank(message = "사번을 입력해 주세요.")
        @Size(max = 50, message = "사번은 50자 이내로 입력해 주세요.")
        String employeeNo,

        @Schema(description = "임직원 이름", example = "홍길동")
        @NotBlank(message = "이름을 입력해 주세요.")
        @Size(max = 100, message = "이름은 100자 이내로 입력해 주세요.")
        String name,

        @Schema(description = "휴대전화 번호", example = "010-1234-5678")
        @NotBlank(message = "휴대전화 번호를 입력해 주세요.")
        @Size(max = 20, message = "휴대전화 번호는 20자 이내로 입력해 주세요.")
        @Pattern(regexp = "^0\\d{1,2}-?\\d{3,4}-?\\d{4}$", message = "전화번호 형식을 확인해 주세요.")
        String phoneNumber,

        @Schema(description = "사내 이메일", example = "employee@teamwell.test")
        @NotBlank(message = "사내 이메일을 입력해 주세요.")
        @Email(message = "사내 이메일 형식을 확인해 주세요.")
        @Size(max = 254, message = "사내 이메일은 254자 이내로 입력해 주세요.")
        String workEmail,

        @Schema(description = "생년월일", example = "1990-01-15")
        @NotNull(message = "생년월일을 입력해 주세요.")
        @Past(message = "생년월일은 오늘보다 이전 날짜여야 합니다.")
        LocalDate birthDate,

        @Schema(description = "성별", example = "FEMALE")
        @NotNull(message = "성별을 선택해 주세요.")
        Gender gender,

        @Schema(description = "부서", example = "인사팀")
        @NotBlank(message = "부서를 입력해 주세요.")
        @Size(max = 100, message = "부서는 100자 이내로 입력해 주세요.")
        String department,

        @Schema(description = "직급", example = "대리")
        @NotBlank(message = "직급을 입력해 주세요.")
        @Size(max = 100, message = "직급은 100자 이내로 입력해 주세요.")
        String jobTitle,

        @Schema(description = "입사일", example = "2020-03-02")
        @NotNull(message = "입사일을 입력해 주세요.")
        @PastOrPresent(message = "입사일은 미래 날짜로 입력할 수 없습니다.")
        LocalDate joinedOn) {
}
