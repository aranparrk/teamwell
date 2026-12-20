package com.teamwell.backend.auth;

import com.teamwell.backend.account.AccountRole;

/**
 * 토큰 검사를 통과한 "지금 로그인한 사람" 정보. 인증 필터가 만들어 SecurityContext에 넣는다.
 * 컨트롤러에서는 {@code @AuthenticationPrincipal AuthenticatedAccount account}로 꺼내 쓴다.
 * 기업·본인 데이터 확인은 요청 값이 아니라 이 accountId를 기준으로 한다(BE-23).
 *
 * @param accountId 계정 ID(토큰의 sub)
 * @param sessionId 세션 ID(토큰의 sid)
 * @param role      계정 역할(토큰의 role)
 */
public record AuthenticatedAccount(Long accountId, Long sessionId, AccountRole role) {
}
