package com.teamwell.backend.auth;

import java.net.URI;
import java.time.Duration;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Google 로그인·가입·재소속·연결이 함께 쓰는 인증 API(AUTH 명세 002~004).
 */
@Tag(name = "AUTH Google 인증 API", description = "Google 인증 시작, Google 콜백, 인증 결과 교환")
@Validated
@RestController
@RequestMapping("/api/v1/auth/google")
public class GoogleLoginController {

    static final String FLOW_COOKIE_NAME = "TW_OAUTH_FLOW";
    static final String RESULT_COOKIE_NAME = "TW_OAUTH_RESULT";
    private static final String COOKIE_PATH = "/api/v1/auth/google";

    /** 콜백이 끝나면 돌아갈 화면. 요청 값으로 받지 않고 고정해 다른 사이트로 보내지 못하게 한다. */
    private static final URI COMPLETE_PAGE = URI.create("/auth/google/complete");

    private final GoogleLoginService googleLoginService;
    private final RefreshCookieProvider refreshCookieProvider;
    private final boolean cookieSecure;
    private final Duration flowExpiration;
    private final Duration resultExpiration;

    public GoogleLoginController(GoogleLoginService googleLoginService, RefreshCookieProvider refreshCookieProvider,
            @Value("${teamwell.auth.refresh-cookie-secure}") boolean cookieSecure,
            @Value("${teamwell.auth.google.flow-expiration}") Duration flowExpiration,
            @Value("${teamwell.auth.google.result-expiration}") Duration resultExpiration) {
        this.googleLoginService = googleLoginService;
        this.refreshCookieProvider = refreshCookieProvider;
        this.cookieSecure = cookieSecure;
        this.flowExpiration = flowExpiration;
        this.resultExpiration = resultExpiration;
    }

    @Operation(summary = "Google 인증 시작",
            description = "로그인·가입·재소속·계정 연결 목적에 맞는 사람인지 확인하고 브라우저가 이동할 Google 주소를 줍니다.")
    @ApiResponse(responseCode = "409", description = "이미 Google이 연결된 계정 (INVALID_STATE)")
    @ApiResponse(responseCode = "429",
            description = "같은 IP에서 너무 많이 시작했거나 현재 비밀번호를 여러 번 틀림 (RATE_LIMITED)")
    @ApiResponse(responseCode = "503", description = "서버에 Google 설정이 없음 (SERVICE_UNAVAILABLE)")
    @PostMapping("/authorizations")
    public ResponseEntity<DataResponse<GoogleAuthorizationResponse>> start(
            @Parameter(description = "CSRF 방어용 고정 헤더. 값은 1", example = "1")
            @RequestHeader(name = AuthController.CSRF_HEADER, required = false) String csrfHeader,
            @Parameter(hidden = true)   // 로그인하지 않았으면 null이다. LINK만 로그인이 필요하다
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Valid @RequestBody GoogleAuthorizationRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthController.requireCsrfHeader(csrfHeader);
        GoogleLoginService.StartResult result = googleLoginService.start(principal, request, httpRequest);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookie(FLOW_COOKIE_NAME, result.flowKey(), flowExpiration))
                .body(DataResponse.of(result.response()));
    }

    @Operation(summary = "Google 콜백",
            description = "Google이 브라우저를 돌려보내는 주소로, 결과를 확인해 보관하고 완료 화면으로 보냅니다.")
    @GetMapping("/callback")
    public ResponseEntity<Void> callback(
            @Parameter(description = "Google이 준 1회용 코드. 취소하면 없다", example = "example-code")
            @RequestParam(required = false) String code,
            @Parameter(description = "시작할 때 만든 확인 값", example = "example-state")
            @RequestParam(required = false) String state,
            @Parameter(description = "취소·실패 이유", example = "access_denied")
            @RequestParam(required = false) String error,
            @Parameter(hidden = true)
            @CookieValue(name = FLOW_COOKIE_NAME, required = false) String flowKey
    ) {
        // 우리가 시작하지 않은 요청도 완료 화면으로 보낸다. 결과 쿠키가 없으므로 화면이 "처음부터 다시"를 안내한다.
        String resultCookie = googleLoginService.handleCallback(flowKey, code, state, error)
                .map(resultKey -> cookie(RESULT_COOKIE_NAME, resultKey, resultExpiration))
                .orElseGet(() -> cookie(RESULT_COOKIE_NAME, "", Duration.ZERO));
        return ResponseEntity.status(HttpStatus.SEE_OTHER)
                .location(COMPLETE_PAGE)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookie(FLOW_COOKIE_NAME, "", Duration.ZERO), resultCookie)
                .build();
    }

    @Operation(summary = "Google 인증 결과 교환",
            description = "콜백이 보관한 결과를 한 번만 꺼내 로그인하거나, 가입·재소속용 증표를 주거나, 본인 계정에 연결합니다.")
    @ApiResponse(responseCode = "409",
            description = "다른 계정에 연결된 Google (DUPLICATE_RESOURCE), 이미 다른 Google이 연결된 계정이거나 "
                    + "재소속하려는 계정에 이전 회사 소속이 남아 있음 (INVALID_STATE)")
    @PostMapping("/exchange")
    public ResponseEntity<DataResponse<GoogleExchangeResponse>> exchange(
            @Parameter(description = "CSRF 방어용 고정 헤더. 값은 1", example = "1")
            @RequestHeader(name = AuthController.CSRF_HEADER, required = false) String csrfHeader,
            @Parameter(hidden = true)
            @CookieValue(name = RESULT_COOKIE_NAME, required = false) String resultKey
    ) {
        AuthController.requireCsrfHeader(csrfHeader);
        GoogleLoginService.ExchangeResult result = googleLoginService.exchange(resultKey);
        ResponseEntity.BodyBuilder response = ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookie(RESULT_COOKIE_NAME, "", Duration.ZERO));
        if (result.login() != null) {
            response.header(HttpHeaders.SET_COOKIE, refreshCookieProvider.create(result.login()).toString());
        }
        return response.body(DataResponse.of(result.response()));
    }

    private String cookie(String name, String value, Duration maxAge) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")    // Strict면 Google에서 돌아오는 이동에 쿠키가 붙지 않아 콜백을 확인할 수 없다.
                .path(COOKIE_PATH)
                .maxAge(maxAge)
                .build()
                .toString();
    }
}
