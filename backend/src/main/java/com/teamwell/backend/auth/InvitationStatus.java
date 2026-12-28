package com.teamwell.backend.auth;

/**
 * 초대 링크를 열었을 때의 상태. 화면은 이 값을 보고 가입 폼을 열거나 안내 문구를 보여 준다.
 */
public enum InvitationStatus {
    /** 가입할 수 있는 링크 */
    VALID,

    /** 발급 후 30분이 지난 링크 */
    EXPIRED,

    /** 운영자가 취소했거나 새 링크를 다시 보내 못 쓰게 된 링크 */
    REVOKED,

    /** 이미 가입에 쓴 링크 */
    USED,

    /** 없는 토큰이거나 가입할 수 없는 명부. 이유는 구분하지 않는다. */
    INVALID
}
