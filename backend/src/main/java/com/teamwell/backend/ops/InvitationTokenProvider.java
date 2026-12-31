package com.teamwell.backend.ops;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Objects;

import org.springframework.stereotype.Component;

/**
 * 기업 담당자 초대 토큰을 생성하고 해시 및 만료 시각을 계산한다.
 *
 * 원본 토큰은 초대 링크에만 사용하고 DB에는 해시값만 저장한다.
 */
@Component
public class InvitationTokenProvider {

    private static final int TOKEN_BYTE_LENGTH = 32;
    private static final Duration INVITATION_VALIDITY = Duration.ofMinutes(30);
    private static final String HASH_ALGORITHM = "SHA-256";

    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * 예측하기 어려운 URL-safe 초대 토큰을 생성한다.
     *
     * @return 초대 링크에 사용할 원본 토큰
     */
    public String generateToken() {
        byte[] tokenBytes = new byte[TOKEN_BYTE_LENGTH];
        secureRandom.nextBytes(tokenBytes);

        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(tokenBytes);
    }

    /**
     * 원본 토큰을 SHA-256으로 해시한다.
     *
     * @param token 초대 링크에 포함된 원본 토큰
     * @return DB에 저장할 32바이트 해시
     */
    public byte[] hashToken(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("초대 토큰은 비어 있을 수 없습니다.");
        }

        try {
            MessageDigest messageDigest = MessageDigest.getInstance(HASH_ALGORITHM);
            return messageDigest.digest(token.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            // Java 표준 환경에서 SHA-256을 사용할 수 없는 경우 정상적인 발급을 진행하지 않는다.
            throw new IllegalStateException("초대 토큰 해시 생성에 실패했습니다.", e);
        }
    }

    /**
     * 초대 발급 시각을 기준으로 만료 시각을 계산한다.
     *
     * @param issuedAt 초대 토큰 발급 시각
     * @return 발급 시각으로부터 30분 뒤의 만료 시각
     */
    public LocalDateTime calculateExpiresAt(LocalDateTime issuedAt) {
        Objects.requireNonNull(issuedAt, "초대 발급 시각은 필수입니다.");

        return issuedAt.plus(INVITATION_VALIDITY);
    }
}