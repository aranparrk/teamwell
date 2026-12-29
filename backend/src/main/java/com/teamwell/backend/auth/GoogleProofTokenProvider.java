package com.teamwell.backend.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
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
 * 가입용 Google 증표(googleProofToken)를 만들고 검사한다. "이 가입 증표의 주인이 이 Google 계정을 확인했다"는 짧은 확인증이다.
 * 가입 증표와 같은 방식으로 암호화하지만, 키와 받는 곳(aud)이 달라 서로 바꿔 쓸 수 없다.
 */
@Component
public class GoogleProofTokenProvider {

    private static final String INVALID_TOKEN_MESSAGE = "Google 인증이 만료되었습니다. Google로 다시 진행해 주세요.";
    private static final String AUDIENCE = "teamwell-google-proof";
    private static final String KEY_PURPOSE = "teamwell-google-proof:";
    private static final String EMAIL_CLAIM = "email";
    private static final String EMAIL_VERIFIED_CLAIM = "ev";
    private static final String SIGNUP_FINGERPRINT_CLAIM = "sfp";

    private final SecretKey key;
    private final String issuer;
    private final Duration expiration;

    public GoogleProofTokenProvider(
            @Value("${teamwell.jwt.secret}") String secret,
            @Value("${teamwell.jwt.issuer}") String issuer,
            @Value("${teamwell.auth.google.flow-expiration}") Duration expiration
    ) {
        this.key = new SecretKeySpec(AffiliationTokenProvider.sha256(KEY_PURPOSE + secret), "AES");
        this.issuer = issuer;
        this.expiration = expiration;
    }

    public String createToken(GoogleIdentity identity, String signupToken) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(identity.subject())
                .claim(EMAIL_CLAIM, identity.email())
                .claim(EMAIL_VERIFIED_CLAIM, identity.emailVerified())
                .claim(SIGNUP_FINGERPRINT_CLAIM, fingerprint(signupToken))
                .issuer(issuer)
                .audience().add(AUDIENCE).and()
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(expiration)))
                .encryptWith(key, Jwts.ENC.A256GCM)
                .compact();
    }

    /**
     * @param signupToken 함께 보낸 가입 증표. Google 인증을 시작할 때 쓴 증표와 같아야 한다
     * @throws BusinessException 401 AUTH_REQUIRED: 만료·위조·형식 오류, 다른 가입 증표에 준 Google 증표
     */
    public GoogleIdentity parse(String token, String signupToken) {
        try {
            Claims claims = Jwts.parser()
                    .decryptWith(key)
                    .requireIssuer(issuer)
                    .requireAudience(AUDIENCE)
                    .require(SIGNUP_FINGERPRINT_CLAIM, fingerprint(signupToken))
                    .build()
                    .parseEncryptedClaims(token)
                    .getPayload();
            return new GoogleIdentity(claims.getSubject(),
                    claims.get(EMAIL_CLAIM, String.class),
                    claims.get(EMAIL_VERIFIED_CLAIM, Boolean.class));
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.AUTH_REQUIRED, INVALID_TOKEN_MESSAGE);
        }
    }

    /** 증표 안에 증표를 통째로 넣지 않으려고 해시만 담는다. */
    private static String fingerprint(String signupToken) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(AffiliationTokenProvider.sha256(signupToken));
    }
}
