package com.teamwell.backend.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import com.teamwell.backend.account.AccountRole;
import org.springframework.security.test.context.support.WithSecurityContext;

/**
 * 테스트용 가짜 로그인. 테스트 메서드나 클래스에 붙이면 토큰 없이 그 계정으로 로그인한 상태가 된다.
 * <p>
 * 실제 요청에서 JwtAuthenticationFilter가 만드는 것과 같은 모양(AuthenticatedAccount + ROLE_역할)을 넣는다.
 * 그래서 컨트롤러의 {@code @AuthenticationPrincipal AuthenticatedAccount}와 hasRole 검사가 그대로 동작한다.
 * <p>
 * 회사 ID는 넣지 않는다. 서비스가 accountId로 계정의 소속 회사를 찾아야 한다(BE-23).
 * 그러니 테스트에서는 그 계정이 DB에 실제로 있어야 소속 검사까지 확인할 수 있다.
 *
 * <pre>{@code
 * @Test
 * @WithAuthenticatedAccount(accountId = 3, role = AccountRole.HEALTH_MANAGER)
 * void 보건_담당자는_목록을_본다() { ... }
 * }</pre>
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@WithSecurityContext(factory = WithAuthenticatedAccountSecurityContextFactory.class)
public @interface WithAuthenticatedAccount {

    /** 로그인한 계정 ID(토큰의 sub). */
    long accountId() default 1L;

    /** 로그인한 계정 역할(토큰의 role). */
    AccountRole role() default AccountRole.EMPLOYEE;

    /** 로그인 세션 ID(토큰의 sid). 0이면 세션 없음(null)으로 본다. */
    long sessionId() default 0L;
}
