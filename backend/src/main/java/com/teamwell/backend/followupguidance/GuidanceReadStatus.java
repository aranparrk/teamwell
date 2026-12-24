package com.teamwell.backend.followupguidance;

/**
 * 안내 발송 이력의 열람 상태 조건(API-HEALTH-017). 직원이 안내를 처음 연 적이 있으면 READ다.
 */
public enum GuidanceReadStatus {
    READ,
    UNREAD
}
