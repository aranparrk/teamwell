package com.teamwell.backend.ops;

/** 초대 필요 기업의 하위 필터(API-OPS-007). 가입 상태 필터가 INVITE_REQUIRED일 때만 쓴다. */
public enum InviteStatusFilter {
    ALL,
    NOT_SENT,
    FAILED,
    EXPIRED
}
