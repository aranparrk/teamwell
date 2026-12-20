package com.teamwell.backend.auth;

import com.teamwell.backend.account.AccountRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * 요청마다 Authorization: Bearer 토큰을 검사해, 맞으면 "로그인한 사람"으로 등록한다.
 *
 * <p>토큰이 없거나 틀려도 여기서 바로 막지 않고 다음으로 넘긴다. 로그인 없이 열어 둔 주소(permitAll)는 그대로 통과하고,
 * 로그인이 필요한 주소는 Spring Security가 {@link SecurityErrorHandler}로 401을 낸다. 오류 응답을 한 곳에서만 만들기 위함이다.
 *
 * <p>@Component를 붙이지 않는다. 붙이면 Spring Boot가 일반 서블릿 필터로도 등록해 요청마다 두 번 돈다.
 * SecurityConfig에서 직접 만들어 보안 필터 체인에만 넣는다.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenProvider jwtTokenProvider;

    public JwtAuthenticationFilter(JwtTokenProvider jwtTokenProvider) {
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            authenticate(header.substring(BEARER_PREFIX.length()));
        }
        filterChain.doFilter(request, response);
    }

    private void authenticate(String token) {
        try {
            Claims claims = jwtTokenProvider.parse(token);
            AccountRole role = AccountRole.valueOf(claims.get(JwtTokenProvider.ROLE_CLAIM, String.class));
            AuthenticatedAccount account = new AuthenticatedAccount(
                    Long.valueOf(claims.getSubject()),
                    claims.get(JwtTokenProvider.SESSION_ID_CLAIM, Long.class),
                    role);
            // hasRole("OPERATOR")는 "ROLE_OPERATOR" 권한을 찾으므로 접두사를 붙인다.
            List<SimpleGrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
            SecurityContextHolder.getContext().setAuthentication(
                    UsernamePasswordAuthenticationToken.authenticated(account, null, authorities));
        } catch (JwtException | IllegalArgumentException | NullPointerException e) {
            // 만료·위조·형식 오류·필수 칸 누락 토큰은 "로그인 안 한 상태"로 둔다. 로그인이 필요한 주소면 401이 나간다.
            // 토큰 원문은 로그에 남기지 않는다(BE-24, COM-08).
            SecurityContextHolder.clearContext();
        }
    }
}
