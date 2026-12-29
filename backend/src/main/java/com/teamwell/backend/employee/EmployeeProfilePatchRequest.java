package com.teamwell.backend.employee;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 인사 담당자의 임직원 명부 부분 수정 요청. null 항목은 기존 값을 유지한다. */
public record EmployeeProfilePatchRequest(

        @Schema(description = "사번", example = "E0001", nullable = true)
        @Size(max = 50, message = "사번은 50자 이내로 입력해 주세요.")
        @Pattern(regexp = "(?s).*\\S.*", message = "사번은 비워 둘 수 없습니다.")
        @JsonSetter(nulls = Nulls.FAIL) String employeeNo,

        @Schema(description = "임직원 이름", example = "홍길동", nullable = true)
        @Size(max = 100, message = "이름은 100자 이내로 입력해 주세요.")
        @Pattern(regexp = "(?s).*\\S.*", message = "이름은 비워 둘 수 없습니다.")
        @JsonSetter(nulls = Nulls.FAIL) String name,

        @Schema(description = "휴대전화 번호", example = "010-1234-5678", nullable = true)
        @Size(max = 20, message = "휴대전화 번호는 20자 이내로 입력해 주세요.")
        @Pattern(regexp = "^0\\d{1,2}-?\\d{3,4}-?\\d{4}$", message = "전화번호 형식을 확인해 주세요.")
        @JsonSetter(nulls = Nulls.FAIL) String phoneNumber,

        @Schema(description = "사내 이메일", example = "employee@teamwell.test", nullable = true)
        @Email(message = "사내 이메일 형식을 확인해 주세요.")
        @Size(max = 254, message = "사내 이메일은 254자 이내로 입력해 주세요.")
        @Pattern(regexp = "(?s).*\\S.*", message = "사내 이메일은 비워 둘 수 없습니다.")
        @JsonSetter(nulls = Nulls.FAIL) String workEmail,

        @Schema(description = "생년월일", example = "1990-01-15", nullable = true)
        @Past(message = "생년월일은 오늘보다 이전 날짜여야 합니다.")
        @JsonSetter(nulls = Nulls.FAIL) LocalDate birthDate,

        @Schema(description = "성별", example = "FEMALE", nullable = true)
        @JsonSetter(nulls = Nulls.FAIL) Gender gender,

        @Schema(description = "부서", example = "인사팀", nullable = true)
        @Size(max = 100, message = "부서는 100자 이내로 입력해 주세요.")
        @Pattern(regexp = "(?s).*\\S.*", message = "부서는 비워 둘 수 없습니다.")
        @JsonSetter(nulls = Nulls.FAIL) String department,

        @Schema(description = "직급", example = "대리", nullable = true)
        @Size(max = 100, message = "직급은 100자 이내로 입력해 주세요.")
        @Pattern(regexp = "(?s).*\\S.*", message = "직급은 비워 둘 수 없습니다.")
        @JsonSetter(nulls = Nulls.FAIL) String jobTitle,

        @Schema(description = "입사일", example = "2020-03-02", nullable = true)
        @PastOrPresent(message = "입사일은 미래 날짜로 입력할 수 없습니다.")
        @JsonSetter(nulls = Nulls.FAIL) LocalDate joinedOn) {

    public boolean isEmpty() {
        return employeeNo == null && name == null && phoneNumber == null && workEmail == null
                && birthDate == null && gender == null && department == null && jobTitle == null && joinedOn == null;
    }
}
