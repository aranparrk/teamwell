package com.teamwell.backend.account;

/**
 * 본인 인증을 한 이유(auth_verifications.purpose). DB ENUM 값과 이름이 같아야 한다.
 */
public enum VerificationPurpose {
    /** 임직원 가입 문자 인증 */
    SIGNUP_SMS,
    /** 현재 API에서는 쓰지 않는다. */
    SIGNUP_EMAIL,
    /** 현재 API에서는 쓰지 않는다. */
    SET_PASSWORD_EMAIL,
    /** 비밀번호 재설정. 이름과 달리 문자로 인증한다(AUTH 명세 API-AUTH-017). */
    PASSWORD_RESET_EMAIL
}
