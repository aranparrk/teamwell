package com.teamwell.backend.auth;

import java.time.Duration;
import java.time.LocalDateTime;

import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 로그인·토큰 API(AUTH 명세). Refresh Token은 본문이 아니라 HttpOnly 쿠키 TW_REFRESH로만 주고받는다.
 */
@Tag(name = "AUTH 로그인 API", description = "일반 로그인, 토큰 갱신, 로그아웃")
@Validated
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    /** Refresh Token 쿠키 이름(AUTH 명세 1.3) */
    public static final String REFRESH_COOKIE_NAME = "TW_REFRESH";
    /** 쿠키를 갱신·로그아웃 주소에만 보내도록 경로를 좁힌다(AUTH 명세 1.3 제안 경로). */
    private static final String REFRESH_COOKIE_PATH = "/api/v1/auth";

    /** 쿠키를 다루는 요청에 붙여야 하는 고정 헤더. 다른 사이트의 단순 폼 전송을 막는다(AUTH 명세 1.3). */
    private static final String CSRF_HEADER = "X-CSRF-Protection";
    private static final String CSRF_HEADER_VALUE = "1";

    private final AuthService authService;
    private final boolean refreshCookieSecure;

    public AuthController(AuthService authService,
            @Value("${teamwell.auth.refresh-cookie-secure}") boolean refreshCookieSecure) {
        this.authService = authService;
        this.refreshCookieSecure = refreshCookieSecure;
    }

    @Operation(summary = "일반 로그인", description = "이메일과 비밀번호를 확인해 Access Token을 주고 Refresh Token을 HttpOnly 쿠키로 내려줍니다.")
    @ApiResponse(responseCode = "401", description = "INVALID_CREDENTIALS: 이메일이 없거나 비밀번호가 틀림(구분하지 않음)")
    @ApiResponse(responseCode = "403", description = "FORBIDDEN: 비활성 계정, 현재 소속 없음, 또는 X-CSRF-Protection 헤더 누락")
    @PostMapping("/login")
    public ResponseEntity<DataResponse<LoginResponse>> login(
            @Parameter(description = "CSRF 방어용 고정 헤더. 값은 1", example = "1")
            @RequestHeader(name = CSRF_HEADER, required = false) String csrfHeader,
            @Valid @RequestBody LoginRequest request
    ) {
        requireCsrfHeader(csrfHeader);
        AuthService.LoginResult result = authService.login(request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())   // 토큰이 든 응답은 브라우저·프록시에 저장하지 않는다(AUTH 명세 1.2).
                .header(HttpHeaders.SET_COOKIE, refreshCookie(result).toString())
                .body(DataResponse.of(result.response()));
    }

    @Operation(summary = "Access Token 갱신",
            description = "Refresh Token 쿠키로 Access Token을 다시 발급하고 Refresh Token을 새 값으로 바꿉니다. 세션 만료 시각(로그인 후 8시간)은 바뀌지 않습니다.")
    @ApiResponse(responseCode = "401", description = "AUTH_REQUIRED: 쿠키 없음, 이미 쓴(회전된) 토큰, 만료·폐기된 세션")
    @ApiResponse(responseCode = "403", description = "FORBIDDEN: 비활성 계정, 현재 소속 없음, 또는 X-CSRF-Protection 헤더 누락")
    @PostMapping("/token/refresh")
    public ResponseEntity<DataResponse<LoginResponse>> refresh(
            @Parameter(description = "CSRF 방어용 고정 헤더. 값은 1", example = "1")
            @RequestHeader(name = CSRF_HEADER, required = false) String csrfHeader,
            @Parameter(hidden = true)   // 브라우저가 알아서 보내는 HttpOnly 쿠키라 Swagger 입력칸에서 숨긴다
            @CookieValue(name = REFRESH_COOKIE_NAME, required = false) String refreshToken
    ) {
        requireCsrfHeader(csrfHeader);
        AuthService.LoginResult result = authService.refresh(refreshToken);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, refreshCookie(result).toString())
                .body(DataResponse.of(result.response()));
    }

    @Operation(summary = "로그아웃",
            description = "Refresh Token 쿠키 또는 Access Token의 세션을 폐기하고 쿠키를 지웁니다. 이미 로그아웃했거나 아무 증표가 없어도 204를 줍니다.")
    @ApiResponse(responseCode = "204", description = "로그아웃 완료(본문 없음)")
    @ApiResponse(responseCode = "403", description = "FORBIDDEN: 쿠키가 있는데 X-CSRF-Protection 헤더 누락, 또는 쿠키와 Access Token이 서로 다른 세션")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @Parameter(description = "CSRF 방어용 고정 헤더. 쿠키가 있으면 필수, 값은 1", example = "1")
            @RequestHeader(name = CSRF_HEADER, required = false) String csrfHeader,
            @Parameter(hidden = true)
            @CookieValue(name = REFRESH_COOKIE_NAME, required = false) String refreshToken,
            @Parameter(hidden = true)   // 토큰이 없거나 만료됐으면 null이다(이 주소는 로그인 없이도 부를 수 있다)
            @AuthenticationPrincipal AuthenticatedAccount principal
    ) {
        // 쿠키는 브라우저가 알아서 붙이므로 다른 사이트가 로그아웃을 시킬 수 있다. 쿠키가 올 때만 헤더를 확인한다.
        if (refreshToken != null && !refreshToken.isBlank()) {
            requireCsrfHeader(csrfHeader);
        }
        authService.logout(refreshToken, principal);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, expiredRefreshCookie().toString())
                .build();
    }

    private void requireCsrfHeader(String csrfHeader) {
        if (!CSRF_HEADER_VALUE.equals(csrfHeader)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "잘못된 요청입니다. 페이지를 새로고침한 뒤 다시 시도해 주세요.");
        }
    }

    private ResponseCookie refreshCookie(AuthService.LoginResult result) {
        // 쿠키 수명을 세션의 절대 만료와 맞춘다. 브라우저가 만료된 쿠키를 알아서 버린다.
        Duration maxAge = Duration.between(LocalDateTime.now(), result.refreshTokenExpiresAt());
        return refreshCookie(result.refreshToken(), maxAge);
    }

    /** 로그아웃용: 빈 값·Max-Age=0으로 덮어써 브라우저가 쿠키를 지우게 한다. 경로·속성이 같아야 같은 쿠키로 본다. */
    private ResponseCookie expiredRefreshCookie() {
        return refreshCookie("", Duration.ZERO);
    }

    private ResponseCookie refreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE_NAME, value)
                .httpOnly(true)                 // 자바스크립트로 읽지 못하게 해 XSS로 토큰이 새지 않게 한다.
                .secure(refreshCookieSecure)    // HTTPS에서만 보낸다. 내 PC(http) 개발은 local 프로필에서 끈다.
                .sameSite("Strict")             // 다른 사이트에서 시작한 요청에는 쿠키를 붙이지 않는다.
                .path(REFRESH_COOKIE_PATH)
                .maxAge(maxAge)
                .build();
    }
}
