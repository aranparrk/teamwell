package com.teamwell.backend.auth;

/**
 * Google 인증 결과를 교환한 상태(API-AUTH-004).
 */
public enum GoogleExchangeStatus {
    /** 로그인됨 */
    AUTHENTICATED,

    /** 가입에 쓸 Google 계정을 확인함. 아직 계정은 만들지 않았다 */
    SIGNUP_VERIFIED,

    /** 본인 계정에 연결됨 */
    LINKED,

    /** Google 화면에서 사용자가 취소함 */
    CANCELLED,

    /** Google 확인에 실패함 */
    FAILED
}
