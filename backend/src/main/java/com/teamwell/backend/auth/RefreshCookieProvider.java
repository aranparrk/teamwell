package com.teamwell.backend.auth;

import java.time.Duration;
import java.time.LocalDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * Refresh Token 쿠키(TW_REFRESH)를 만든다. 일반 로그인과 Google 로그인이 같은 속성의 쿠키를 쓰게 한 곳에 둔다.
 */
@Component
public class RefreshCookieProvider {

    /** 쿠키를 로그인·갱신·로그아웃 주소에만 보내도록 경로를 좁힌다(AUTH 명세 1.3). */
    private static final String COOKIE_PATH = "/api/v1/auth";

    private final boolean secure;

    public RefreshCookieProvider(@Value("${teamwell.auth.refresh-cookie-secure}") boolean secure) {
        this.secure = secure;
    }

    public ResponseCookie create(AuthService.LoginResult result) {
        // 쿠키 수명을 세션의 절대 만료와 맞춘다. 브라우저가 만료된 쿠키를 알아서 버린다.
        Duration maxAge = Duration.between(LocalDateTime.now(), result.refreshTokenExpiresAt());
        return create(result.refreshToken(), maxAge);
    }

    /** 로그아웃용: 빈 값·Max-Age=0으로 덮어써 브라우저가 쿠키를 지우게 한다. 경로·속성이 같아야 같은 쿠키로 본다. */
    public ResponseCookie createExpired() {
        return create("", Duration.ZERO);
    }

    private ResponseCookie create(String value, Duration maxAge) {
        return ResponseCookie.from(AuthController.REFRESH_COOKIE_NAME, value)
                .httpOnly(true)         // 자바스크립트로 읽지 못하게 해 XSS로 토큰이 새지 않게 한다.
                .secure(secure)         // HTTPS에서만 보낸다. 내 PC(http) 개발은 local 프로필에서 끈다.
                .sameSite("Strict")     // 다른 사이트에서 시작한 요청에는 쿠키를 붙이지 않는다.
                .path(COOKIE_PATH)
                .maxAge(maxAge)
                .build();
    }
}
