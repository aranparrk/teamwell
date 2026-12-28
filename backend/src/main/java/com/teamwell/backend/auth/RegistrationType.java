package com.teamwell.backend.auth;

/**
 * 가입 유형. 무엇으로 본인을 확인했는지에 따라 서버가 정한다.
 */
public enum RegistrationType {
    /** 기업코드·사번과 문자 인증으로 가입하는 임직원 */
    EMPLOYEE,

    /** 운영자가 보낸 초대 링크로 가입하는 최초 인사 담당자 */
    FIRST_COMPANY_ADMIN
}
