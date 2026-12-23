package com.teamwell.backend.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 소속 확인 증표(affiliationToken)를 만들고 검사한다. "명부에 있는 이 임직원이 가입을 진행 중"이라는 짧은 확인증이다.
 * <p>
 * 로그인 토큰(JWT)은 서명만 해서 내용을 누구나 읽을 수 있다. 증표는 로그인 전 사람에게 주므로
 * 내용(명부 번호, 전화번호 지문)을 읽지 못하게 암호화한다(JWE). 키도 달라서 로그인 토큰으로는 쓸 수 없다.
 */
@Component
public class AffiliationTokenProvider {

    /** 이 증표를 받을 수 있는 곳. 로그인 토큰의 aud와 다르게 둔다. */
    static final String AUDIENCE = "teamwell-affiliation";
    /** 발급 뒤 명부 전화번호가 바뀌었는지 비교할 값을 담는 칸 이름 */
    static final String PHONE_FINGERPRINT_CLAIM = "phone";

    static final String INVALID_TOKEN_MESSAGE = "소속 확인이 만료되었습니다. 기업코드와 사번을 다시 확인해 주세요.";

    private static final String KEY_PURPOSE = "teamwell-affiliation-token:";

    private final SecretKey key;
    private final String issuer;
    private final Duration expiration;

    public AffiliationTokenProvider(
            @Value("${teamwell.jwt.secret}") String secret,
            @Value("${teamwell.jwt.issuer}") String issuer,
            @Value("${teamwell.auth.affiliation-token-expiration}") Duration expiration
    ) {
        // 새 비밀값을 늘리지 않으려고 JWT_SECRET에서 증표 전용 키(32바이트)를 따로 뽑아 쓴다.
        this.key = new SecretKeySpec(sha256(KEY_PURPOSE + secret), "AES");
        this.issuer = issuer;
        this.expiration = expiration;
    }

    /** 이 임직원의 증표를 만든다. 만료 시각은 응답과 토큰이 같도록 초 단위로 맞춘다. */
    public IssuedToken createToken(Employee employee) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = now.plus(expiration);
        String token = Jwts.builder()
                .subject(String.valueOf(employee.getId()))
                .claim(PHONE_FINGERPRINT_CLAIM, fingerprint(employee.getPhoneNumber()))
                .issuer(issuer)
                .audience().add(AUDIENCE).and()
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .encryptWith(key, Jwts.ENC.A256GCM)
                .compact();
        return new IssuedToken(token, expiresAt);
    }

    /**
     * 받은 증표가 우리가 만든 것이고 만료 전인지 검사한 뒤 안에 든 값을 꺼낸다.
     * 명부 상태(퇴사, 전화번호 변경)는 여기서 알 수 없으므로 부른 쪽에서 DB로 다시 확인한다.
     *
     * @throws BusinessException 401 AUTH_REQUIRED: 만료·위조·형식 오류
     */
    public VerifiedToken parse(String token) {
        try {
            Claims claims = Jwts.parser()
                    .decryptWith(key)
                    .requireIssuer(issuer)
                    .requireAudience(AUDIENCE)
                    .build()
                    .parseEncryptedClaims(token)
                    .getPayload();
            return new VerifiedToken(Long.valueOf(claims.getSubject()),
                    claims.get(PHONE_FINGERPRINT_CLAIM, String.class));
        } catch (JwtException | IllegalArgumentException e) {
            // TODO(#57): 팀이 INVALID_AFFILIATION_TOKEN 코드를 합의하면 바꾼다.
            throw new BusinessException(ErrorCode.AUTH_REQUIRED, INVALID_TOKEN_MESSAGE);
        }
    }

    private static String fingerprint(String phoneNumber) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(sha256(phoneNumber));
    }

    static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            // SHA-256은 모든 자바에 들어 있어서 여기 오면 실행 환경이 깨진 것이다. 숨기지 않고 서버 오류로 올린다(COM-07).
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다.", e);
        }
    }

    /** 만든 증표와 만료 시각. API 응답 DTO가 아니다. */
    public record IssuedToken(String token, Instant expiresAt) {
    }

    /** 검사를 통과한 증표에 들어 있던 값. API 응답 DTO가 아니다. */
    public record VerifiedToken(Long employeeId, String phoneFingerprint) {

        /** 증표를 준 뒤 명부 전화번호가 바뀌지 않았는지 확인한다. */
        public boolean matchesPhone(String phoneNumber) {
            return fingerprint(phoneNumber).equals(phoneFingerprint);
        }
    }
}
