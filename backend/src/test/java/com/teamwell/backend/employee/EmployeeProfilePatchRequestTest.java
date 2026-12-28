package com.teamwell.backend.employee;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import tools.jackson.databind.ObjectMapper;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EmployeeProfilePatchRequestTest {

    @Test
    @DisplayName("UT-BE-CORP-009 필수 수정 항목에 명시한 null은 역직렬화 오류가 된다")
    void rejectsExplicitNullForRequiredPatchField() {
        ObjectMapper objectMapper = new ObjectMapper();
        for (String field : List.of("name", "department", "jobTitle")) {
            org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                    objectMapper.readValue("{\"" + field + "\":null}", EmployeeProfilePatchRequest.class))
                    .isInstanceOf(RuntimeException.class);
        }
    }
    @Test
    @DisplayName("UT-BE-CORP-012 부분 수정은 입력된 필드만 검증하고 누락된 필드는 허용한다")
    void validatesOnlyProvidedFields() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            EmployeeProfilePatchRequest valid = new EmployeeProfilePatchRequest(
                    null, "변경 이름", null, null, null, null, null, null, null);

            assertThat(validator.validate(valid)).isEmpty();

            EmployeeProfilePatchRequest invalid = new EmployeeProfilePatchRequest(
                    null, "   ", null, null, null, null, null, null, LocalDate.now().plusDays(1));
            Set<ConstraintViolation<EmployeeProfilePatchRequest>> violations = validator.validate(invalid);

            assertThat(violations)
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .contains("name", "joinedOn");
        }
    }
}
