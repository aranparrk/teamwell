package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 약관 조회와 회원가입 API(AUTH 명세). 로그인 없이 부른다.
 */
@Tag(name = "AUTH 회원가입 API", description = "가입 약관 조회, 이메일·비밀번호 회원가입, Google 회원가입")
@Validated
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class RegistrationController {

    private final RegistrationService registrationService;
    private final TermCatalog termCatalog;

    @Operation(summary = "가입 약관 조회", description = "지금 유효한 약관의 버전·본문·필수 여부를 조회합니다.")
    @GetMapping("/terms")
    public DataResponse<TermsResponse> terms() {
        return DataResponse.of(TermsResponse.from(termCatalog.getTerms()));
    }

    @Operation(summary = "이메일·비밀번호 회원가입",
            description = "본인 인증을 마친 임직원이나 초대받은 최초 인사 담당자의 계정을 만들고 약관 동의를 기록합니다. "
                    + "최초 인사 담당자는 명부 정보를 채우고 기업코드도 발급합니다.")
    @ApiResponse(responseCode = "409",
            description = "이미 쓰는 이메일이거나 이미 가입한 임직원 (DUPLICATE_RESOURCE), "
                    + "약관이 바뀌었거나 가입할 수 없는 소속 상태 (INVALID_STATE)")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/registrations")
    public DataResponse<RegistrationResponse> register(
            @Parameter(description = "CSRF 방어용 고정 헤더. 값은 1", example = "1")
            @RequestHeader(name = AuthController.CSRF_HEADER, required = false) String csrfHeader,
            @Valid @RequestBody RegistrationRequest request
    ) {
        AuthController.requireCsrfHeader(csrfHeader);
        return DataResponse.of(registrationService.register(request));
    }

    @Operation(summary = "Google 회원가입",
            description = "본인 인증과 Google 인증을 마친 사람의 계정을 비밀번호 없이 만들고 약관 동의를 기록합니다. "
                    + "로그인 이메일은 Google이 확인해 준 이메일을 씁니다.")
    @ApiResponse(responseCode = "409",
            description = "이미 쓰는 이메일·Google 계정이거나 이미 가입한 임직원 (DUPLICATE_RESOURCE), "
                    + "약관이 바뀌었거나 가입할 수 없는 상태 (INVALID_STATE)")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/registrations/google")
    public DataResponse<RegistrationResponse> registerWithGoogle(
            @Parameter(description = "CSRF 방어용 고정 헤더. 값은 1", example = "1")
            @RequestHeader(name = AuthController.CSRF_HEADER, required = false) String csrfHeader,
            @Valid @RequestBody GoogleRegistrationRequest request
    ) {
        AuthController.requireCsrfHeader(csrfHeader);
        return DataResponse.of(registrationService.registerWithGoogle(request));
    }
}
