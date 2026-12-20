package com.teamwell.backend.support;

import java.util.List;

import com.teamwell.backend.auth.AuthenticatedAccount;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithSecurityContextFactory;

/**
 * {@link WithAuthenticatedAccount}를 읽어 로그인 상태(SecurityContext)를 만든다.
 */
public class WithAuthenticatedAccountSecurityContextFactory
        implements WithSecurityContextFactory<WithAuthenticatedAccount> {

    @Override
    public SecurityContext createSecurityContext(WithAuthenticatedAccount annotation) {
        Long sessionId = annotation.sessionId() == 0L ? null : annotation.sessionId();
        AuthenticatedAccount account = new AuthenticatedAccount(annotation.accountId(), sessionId, annotation.role());
        // JwtAuthenticationFilter와 같은 방식으로 "ROLE_" 접두사를 붙인다.
        List<SimpleGrantedAuthority> authorities =
                List.of(new SimpleGrantedAuthority("ROLE_" + annotation.role().name()));

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(account, null, authorities));
        return context;
    }
}
