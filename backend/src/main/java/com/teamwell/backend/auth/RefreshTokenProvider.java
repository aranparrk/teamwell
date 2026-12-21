package com.teamwell.backend.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Refresh Token(랜덤 문자열)을 만들고, DB에 저장할 해시로 바꾼다.
 * 원문은 쿠키로만 보내고 DB에는 해시만 저장한다.
 */
@Component
public class RefreshTokenProvider {

    private static final int TOKEN_BYTE_LENGTH = 32;

    private final SecureRandom secureRandom = new SecureRandom();
    private final Duration refreshTokenExpiration;

    public RefreshTokenProvider(
            @Value("${teamwell.jwt.refresh-token-expiration}") Duration refreshTokenExpiration
    ) {
        this.refreshTokenExpiration = refreshTokenExpiration;
    }

    /** 쿠키에 넣을 새 토큰 원문을 만든다. */
    public String createToken() {
        byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
        secureRandom.nextBytes(bytes);  // ← 빈 상자 32칸을 예측 불가능한 랜덤 값으로 채운다
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);  // ← 바이트를 쿠키에 넣을 수 있는 글자(43자)로 바꾼다
    }

    /** 토큰 원문을 SHA-256 해시(32바이트)로 바꾼다. 저장할 때와 찾을 때 둘 다 이걸 쓴다. */
    public byte[] hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");  // ← SHA-256 해시 도구를 꺼낸다
            return digest.digest(token.getBytes(StandardCharsets.UTF_8)); // ← 글자를 바이트로 바꾼 뒤 해시한다. 결과는 항상 32바이트
        } catch (NoSuchAlgorithmException e) {
            // SHA-256은 모든 자바에 들어 있어서 여기 오면 실행 환경이 깨진 것이다. 숨기지 않고 서버 오류로 올린다(COM-07).
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다.", e);
        }
    }

    public Duration getRefreshTokenExpiration() {
        return refreshTokenExpiration;
    }
}
