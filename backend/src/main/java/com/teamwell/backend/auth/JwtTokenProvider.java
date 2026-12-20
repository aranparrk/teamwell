package com.teamwell.backend.auth;

import com.teamwell.backend.account.AccountRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/**
 * 서비스 Access Token(JWT)을 만들고 검사한다.
 *
 * <p>토큰에는 sub(계정 ID), sid(세션 ID), role, iss, aud, iat, exp를 담는다.
 * 일반 요청은 이 클래스로 서명·만료만 검사하고 DB를 다시 보지 않는다.
 * 세션 폐기·소속은 로그인(API-AUTH-001)과 갱신(API-AUTH-005)에서 확인한다.
 */
@Component
public class JwtTokenProvider {

    /** 토큰 안에서 세션 ID를 담는 칸 이름 */
    public static final String SESSION_ID_CLAIM = "sid";
    /** 토큰 안에서 역할을 담는 칸 이름 */
    public static final String ROLE_CLAIM = "role";

    private final SecretKey key;
    private final String issuer;
    private final String audience;
    private final Duration accessTokenExpiration;

    public JwtTokenProvider(
            @Value("${teamwell.jwt.secret}") String secret,
            @Value("${teamwell.jwt.issuer}") String issuer,
            @Value("${teamwell.jwt.audience}") String audience,
            @Value("${teamwell.jwt.access-token-expiration}") Duration accessTokenExpiration
    ) {
        // JWT_SECRET은 Base64 글자로 저장돼 있어서 원래 바이트로 되돌린 뒤 서명 키로 만든다.
        // 되돌린 바이트가 32바이트보다 짧으면 Keys.hmacShaKeyFor가 예외를 던져 서버가 아예 뜨지 않는다(약한 키로 운영하지 않기 위함).
        this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
        this.issuer = issuer;
        this.audience = audience;
        this.accessTokenExpiration = accessTokenExpiration;
    }

    /**
     * 로그인·토큰 갱신에 성공한 계정에 Access Token을 만들어 준다.
     *
     * @param accountId 계정 ID(accounts.id), 토큰의 sub
     * @param sessionId 세션 ID(auth_sessions.id), 토큰의 sid
     * @param role      계정 역할, 토큰의 role
     * @return "eyJ..." 형태의 서명된 JWT 문자열
     */
    public String createAccessToken(Long accountId, Long sessionId, AccountRole role) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(accountId))
                .claim(SESSION_ID_CLAIM, sessionId)
                .claim(ROLE_CLAIM, role.name())
                .issuer(issuer)
                .audience().add(audience).and()
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessTokenExpiration)))
                .signWith(key)
                .compact();
    }

    /**
     * 토큰의 서명·만료·발급자(iss)·대상(aud)을 검사하고 안에 든 값을 꺼낸다.
     *
     * @param token Authorization 헤더에서 "Bearer "를 뗀 JWT 문자열
     * @return 토큰 안의 값(sub, sid, role 등)
     * @throws io.jsonwebtoken.JwtException 서명이 틀리거나, 만료됐거나, 형식이 깨졌거나, iss·aud가 다를 때.
     *                                      여기서 잡지 않고 인증 필터가 처리한다.
     * @throws IllegalArgumentException     토큰이 비어 있을 때
     */
    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .requireIssuer(issuer)
                .requireAudience(audience)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
