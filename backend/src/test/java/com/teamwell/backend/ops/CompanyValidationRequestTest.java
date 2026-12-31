package com.teamwell.backend.ops;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamwell.backend.ops.dto.CompanyValidationRequest;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 기업 등록 입력값의 검증 규칙을 확인한다. */
class CompanyValidationRequestTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @Test
    @DisplayName("UT-BE-OPS-023 입력값 앞뒤 공백 제거")
    void stripsBusinessIdentityFields() {
        var request = new CompanyValidationRequest("  테스트 기업 ", "1234567890",
                " 담당자 ", "admin@example.com", " TEST001 ");

        assertThat(request.companyName()).isEqualTo("테스트 기업");
        assertThat(request.firstAdminName()).isEqualTo("담당자");
        assertThat(request.firstAdminEmployeeNo()).isEqualTo("TEST001");
    }

    @Test
    @DisplayName("UT-BE-OPS-024 사업자등록번호 허용 형식")
    void acceptsBusinessNumberFormats() {
        for (String number : new String[] {"1234567890", "123-45-67890"}) {
            assertThat(validator.validate(request(number))).isEmpty();
        }
    }

    @Test
    @DisplayName("UT-BE-OPS-025 사업자등록번호 잘못된 형식")
    void rejectsInvalidBusinessNumbers() {
        for (String number : new String[] {"12345A7890", "123456789", "12345678901", "123-4-567890"}) {
            assertThat(validator.validate(request(number)))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .contains("businessNumber");
        }
    }

    @Test
    @DisplayName("UT-BE-OPS-026 필수 입력값 전체 누락")
    void rejectsMissingFields() {
        var request = new CompanyValidationRequest(null, null, null, null, null);

        assertThat(validator.validate(request))
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("companyName", "businessNumber", "firstAdminName", "firstAdminEmail", "firstAdminEmployeeNo");
    }

    @Test
    @DisplayName("UT-BE-OPS-027 이메일 형식 및 입력 길이 검증")
    void rejectsInvalidEmailAndLengths() {
        var request = new CompanyValidationRequest("가".repeat(201), "1234567890", "가".repeat(101),
                "invalid-email", "A".repeat(51));

        assertThat(validator.validate(request))
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("companyName", "firstAdminName", "firstAdminEmail", "firstAdminEmployeeNo");
    }

    private CompanyValidationRequest request(String number) {
        return new CompanyValidationRequest("테스트 기업", number, "테스트 담당자", "admin@example.com", "TEST001");
    }
}
