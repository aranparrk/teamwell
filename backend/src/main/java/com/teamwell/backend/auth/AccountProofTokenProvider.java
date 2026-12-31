package com.teamwell.backend.auth;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 재소속용 본인 확인 증표(accountProofToken)를 만들고 검사한다. "이 기존 계정의 주인이 맞다"는 짧은 확인증이다.
 * 가입 증표와 같은 방식으로 암호화하지만, 키와 받는 곳(aud)이 달라 서로 바꿔 쓸 수 없고 로그인 토큰으로도 쓸 수 없다.
 */
@Component
public class AccountProofTokenProvider {

    private static final String INVALID_TOKEN_MESSAGE = "본인 확인이 만료되었습니다. 처음부터 다시 진행해 주세요.";
    private static final String AUDIENCE = "teamwell-account-proof";
    private static final String KEY_PURPOSE = "teamwell-account-proof:";

    private final SecretKey key;
    private final String issuer;
    private final Duration expiration;

    public AccountProofTokenProvider(
            @Value("${teamwell.jwt.secret}") String secret,
            @Value("${teamwell.jwt.issuer}") String issuer,
            @Value("${teamwell.auth.account-proof-token-expiration}") Duration expiration
    ) {
        this.key = new SecretKeySpec(AffiliationTokenProvider.sha256(KEY_PURPOSE + secret), "AES");
        this.issuer = issuer;
        this.expiration = expiration;
    }

    /** 만료 시각은 응답과 토큰이 같도록 초 단위로 맞춘다. */
    public IssuedToken createToken(Long accountId) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = now.plus(expiration);
        String token = Jwts.builder()
                .subject(String.valueOf(accountId))
                .issuer(issuer)
                .audience().add(AUDIENCE).and()
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .encryptWith(key, Jwts.ENC.A256GCM)
                .compact();
        return new IssuedToken(token, expiresAt);
    }

    /**
     * 증표가 가리키는 계정 ID를 꺼낸다. 아직 소속이 없는 계정인지는 부른 쪽에서 DB로 확인한다.
     *
     * @throws BusinessException 401 AUTH_REQUIRED: 만료·위조·형식 오류
     */
    public Long parse(String token) {
        try {
            Claims claims = Jwts.parser()
                    .decryptWith(key)
                    .requireIssuer(issuer)
                    .requireAudience(AUDIENCE)
                    .build()
                    .parseEncryptedClaims(token)
                    .getPayload();
            return Long.valueOf(claims.getSubject());
        } catch (JwtException | IllegalArgumentException e) {
            throw invalidToken();
        }
    }

    static BusinessException invalidToken() {
        return new BusinessException(ErrorCode.AUTH_REQUIRED, INVALID_TOKEN_MESSAGE);
    }

    /** 만든 증표와 만료 시각. API 응답 DTO가 아니다. */
    public record IssuedToken(String token, Instant expiresAt) {
    }
}
