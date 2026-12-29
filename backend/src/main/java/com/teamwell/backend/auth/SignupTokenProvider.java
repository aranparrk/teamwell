package com.teamwell.backend.auth;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Date;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.teamwell.backend.account.AuthVerification;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import com.teamwell.backend.ops.CompanyInvitation;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 가입 증표(signupToken)를 만들고 검사한다. "문자 인증이나 초대 확인까지 끝낸 이 임직원이 가입을 마무리할 수 있다"는 짧은 확인증이다.
 * 소속 확인 증표와 같은 방식으로 암호화하지만, 키와 받는 곳(aud)이 달라 서로 바꿔 쓸 수 없다.
 */
@Component
public class SignupTokenProvider {

    static final String INVALID_TOKEN_MESSAGE = "가입 인증이 만료되었습니다. 기업코드와 사번을 다시 확인해 주세요.";

    private static final String AUDIENCE = "teamwell-signup";
    private static final String VERIFICATION_ID_CLAIM = "vid";
    private static final String INVITATION_ID_CLAIM = "iid";
    private static final String KEY_PURPOSE = "teamwell-signup-token:";

    private final SecretKey key;
    private final String issuer;
    private final Duration expiration;

    public SignupTokenProvider(
            @Value("${teamwell.jwt.secret}") String secret,
            @Value("${teamwell.jwt.issuer}") String issuer,
            @Value("${teamwell.auth.signup-token-expiration}") Duration expiration
    ) {
        this.key = new SecretKeySpec(AffiliationTokenProvider.sha256(KEY_PURPOSE + secret), "AES");
        this.issuer = issuer;
        this.expiration = expiration;
    }

    /** 끝난 문자 인증 한 건에 묶인 가입 증표를 만든다. 만료 시각은 응답과 토큰이 같도록 초 단위로 맞춘다. */
    public IssuedToken createToken(AuthVerification verification) {
        Instant expiresAt = Instant.now().truncatedTo(ChronoUnit.SECONDS).plus(expiration);
        return createToken(verification.getEmployee(), VERIFICATION_ID_CLAIM, verification.getId(), expiresAt);
    }

    /** 초대 한 건에 묶인 가입 증표를 만든다. 초대 링크보다 오래 쓸 수 없게 만료 시각을 초대와 똑같이 맞춘다. */
    public IssuedToken createToken(CompanyInvitation invitation) {
        Instant expiresAt = invitation.getExpiresAt().toInstant(ZoneOffset.UTC);
        return createToken(invitation.getEmployee(), INVITATION_ID_CLAIM, invitation.getId(), expiresAt);
    }

    private IssuedToken createToken(Employee employee, String proofClaim, Long proofId, Instant expiresAt) {
        String token = Jwts.builder()
                .subject(String.valueOf(employee.getId()))
                .claim(proofClaim, proofId)
                .issuer(issuer)
                .audience().add(AUDIENCE).and()
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(expiresAt))
                .encryptWith(key, Jwts.ENC.A256GCM)
                .compact();
        return new IssuedToken(token, expiresAt);
    }

    /**
     * 받은 증표가 우리가 만든 것이고 만료 전인지 검사한 뒤 안에 든 값을 꺼낸다.
     * 이미 가입에 썼는지, 명부가 바뀌었는지는 부른 쪽에서 DB로 확인한다.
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
                    claims.get(VERIFICATION_ID_CLAIM, Long.class),
                    claims.get(INVITATION_ID_CLAIM, Long.class));
        } catch (JwtException | IllegalArgumentException e) {
            // TODO(#57): 팀이 INVALID_SIGNUP_TOKEN 코드를 합의하면 바꾼다.
            throw new BusinessException(ErrorCode.AUTH_REQUIRED, INVALID_TOKEN_MESSAGE);
        }
    }

    /** 만든 증표와 만료 시각. API 응답 DTO가 아니다. */
    public record IssuedToken(String token, Instant expiresAt) {
    }

    /**
     * 검사를 통과한 증표에 들어 있던 값. API 응답 DTO가 아니다.
     * 문자 인증으로 받은 증표면 invitationId가, 초대 링크로 받은 증표면 verificationId가 null이다.
     */
    public record VerifiedToken(Long employeeId, Long verificationId, Long invitationId) {
    }
}
