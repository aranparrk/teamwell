package com.teamwell.backend.followup;

/**
 * 사후관리 상태(follow_up_cases.status). 안내 전 → 관리 중 → 관리 완료, 안내 전에는 지정 취소도 된다.
 */
public enum FollowUpStatus {
    /** 안내 전 */
    PENDING,
    /** 관리 중 */
    IN_PROGRESS,
    /** 관리 완료 */
    COMPLETED,
    /** 지정 취소 */
    CANCELED
}
