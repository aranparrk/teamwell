package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 로그인한 본인의 약관 동의 API(AUTH 명세). 가입할 때의 동의는 RegistrationController가 받는다.
 */
@Tag(name = "AUTH 약관 동의 API", description = "내 약관 동의 현황 조회, 약관 재동의")
@Validated
@RestController
@RequestMapping("/api/v1/accounts/me/term-consents")
@RequiredArgsConstructor
public class TermConsentController {

    private final TermConsentService termConsentService;

    @Operation(summary = "내 약관 동의 현황 조회", description = "지금 유효한 약관마다 로그인한 본인이 동의했는지 조회합니다.")
    @GetMapping
    public DataResponse<TermConsentStatusResponse> status(@AuthenticationPrincipal AuthenticatedAccount principal) {
        return DataResponse.of(termConsentService.getStatus(principal));
    }

    @Operation(summary = "약관 재동의", description = "로그인한 본인이 바뀐 약관에 동의한 버전과 시각을 기록합니다.")
    @ApiResponse(responseCode = "409", description = "동의한 버전이 지금 약관 버전과 다름 (CONSENT_VERSION_MISMATCH)")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public DataResponse<TermConsentResponse> agree(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Valid @RequestBody TermConsentRequest request
    ) {
        return DataResponse.of(termConsentService.agree(principal, request));
    }
}
