package com.teamwell.backend.auth;

/**
 * 검증을 통과한 ID Token에서 꺼낸 Google 사용자. API 응답 DTO가 아니다.
 *
 * @param subject       Google이 사용자마다 주는 바뀌지 않는 값(sub). 계정은 이메일이 아니라 이 값으로 찾는다
 * @param emailVerified Google이 이메일 주인을 확인했는지
 */
public record GoogleIdentity(String subject, String email, boolean emailVerified) {
}
