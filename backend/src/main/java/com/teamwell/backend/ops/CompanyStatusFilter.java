package com.teamwell.backend.ops;

/** 기업 목록의 가입 상태 필터(API-OPS-007). */
public enum CompanyStatusFilter {
    ALL,
    /** 초대 필요: 가입 전이고 쓸 수 있는 초대 링크가 없다(미발송·발송 실패·링크 만료). */
    INVITE_REQUIRED,
    /** 가입 대기: 가입 전이고 초대 링크가 유효하다. */
    PENDING,
    COMPLETED
}
