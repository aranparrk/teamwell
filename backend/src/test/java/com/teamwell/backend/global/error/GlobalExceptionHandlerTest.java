package com.teamwell.backend.global.error;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 공통 오류 응답 형식 단위 테스트. DB 없이 웹 계층만 띄운다(@WebMvcTest).
 * 테스트 전용 컨트롤러로 각 실패 상황을 일부러 만든다.
 */
@WebMvcTest(controllers = GlobalExceptionHandlerTest.TestController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandlerTest.TestController.class)
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvcTester mvc;

    @Test
    @DisplayName("UT-BE-COMMON-001 필수 입력이 비면 400 VALIDATION_FAILED와 칸별 오류를 준다")
    void validationFailedReturnsFieldErrors() {
        assertThat(mvc.post().uri("/test/samples")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"\"}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"error": {"code": "VALIDATION_FAILED", "message": "입력값을 확인해 주세요.",
                          "fieldErrors": [{"field": "name", "message": "이름을 입력해 주세요."}]}}
                        """);
    }

    @Test
    @DisplayName("JSON 형식이 깨지면 400 VALIDATION_FAILED를 준다")
    void malformedJsonReturnsValidationFailed() {
        assertThat(mvc.post().uri("/test/samples")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": "))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.error.code").isEqualTo("VALIDATION_FAILED");
    }

    @Test
    @DisplayName("UT-BE-COMMON-002 업무 규칙 위반은 서비스가 정한 코드와 문구를 준다")
    void businessExceptionReturnsItsCode() {
        assertThat(mvc.get().uri("/test/business-error"))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"error": {"code": "INVALID_STATE", "message": "안내 발송 후에는 취소할 수 없습니다."}}
                        """);
    }

    @Test
    @DisplayName("없는 주소는 404 RESOURCE_NOT_FOUND를 준다")
    void unknownPathReturnsResourceNotFound() {
        assertThat(mvc.get().uri("/test/no-such-path"))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .extractingPath("$.error.code").isEqualTo("RESOURCE_NOT_FOUND");
    }

    @Test
    @DisplayName("예상하지 못한 오류는 500 INTERNAL_ERROR를 주고 내부 내용은 숨긴다")
    void unexpectedExceptionHidesInternalDetail() {
        assertThat(mvc.get().uri("/test/unexpected-error"))
                .hasStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"error": {"code": "INTERNAL_ERROR", "message": "요청을 처리하는 중 오류가 발생했습니다."}}
                        """);
        assertThat(mvc.get().uri("/test/unexpected-error"))
                .body().asString().doesNotContain("SELECT");
    }

    record SampleRequest(
            @NotBlank(message = "이름을 입력해 주세요.")
            @Size(max = 100, message = "이름은 100자 이하로 입력해 주세요.")
            String name
    ) {
    }

    @RestController
    static class TestController {

        @PostMapping("/test/samples")
        String create(@Valid @RequestBody SampleRequest request) {
            return request.name();
        }

        @GetMapping("/test/business-error")
        String businessError() {
            throw new BusinessException(ErrorCode.INVALID_STATE, "안내 발송 후에는 취소할 수 없습니다.");
        }

        @GetMapping("/test/unexpected-error")
        String unexpectedError() {
            throw new IllegalStateException("SELECT * FROM employees 실패");
        }
    }
}
