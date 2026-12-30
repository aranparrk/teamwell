package com.teamwell.backend.employee;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Set;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.ConstraintViolation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EmployeeProfileRequestTest {

    @Test
    @DisplayName("UT-BE-CORP-011 등록 요청은 필수 항목과 입력 형식을 검증한다")
    void validatesRequiredFieldsAndFormats() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            EmployeeProfileRequest invalidRequest = new EmployeeProfileRequest(
                    null, null, "123", "not-an-email", null, null, null, null, null);

            Set<ConstraintViolation<EmployeeProfileRequest>> violations = validator.validate(invalidRequest);

            assertThat(violations)
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .contains("employeeNo", "name", "phoneNumber", "workEmail", "birthDate", "gender",
                            "joinedOn");

            EmployeeProfileRequest validRequest = new EmployeeProfileRequest(
                    "E0001",
                    "홍길동",
                    "010-1234-5678",
                    "employee@teamwell.test",
                    LocalDate.of(1990, 1, 15),
                    Gender.FEMALE,
                    "인사팀",
                    "대리",
                    LocalDate.of(2020, 3, 2));
            assertThat(validator.validate(validRequest)).isEmpty();

            EmployeeProfileRequest withoutOptionalFields = new EmployeeProfileRequest(
                    "E0002", "김길동", "010-9876-5432", "employee2@teamwell.test",
                    LocalDate.of(1991, 2, 15), Gender.MALE, null, null, LocalDate.of(2021, 4, 1));
            assertThat(validator.validate(withoutOptionalFields)).isEmpty();

        }
    }
}
