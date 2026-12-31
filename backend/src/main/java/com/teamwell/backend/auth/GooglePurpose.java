package com.teamwell.backend.auth;

/**
 * Google 인증을 시작한 이유. 돌아온 결과를 어떻게 쓸지 서버가 이 값으로 정한다.
 */
public enum GooglePurpose {
    /** 연결된 Google 계정으로 로그인 */
    LOGIN,

    /** 본인 인증이나 초대 확인을 마친 사람의 가입 */
    SIGNUP,

    /** 소속이 없는 기존 계정을 새 회사에 연결하기 전의 본인 확인 */
    REAFFILIATION,

    /** 로그인한 본인 계정에 Google 연결 */
    LINK
}
