package com.teamwell.backend.examsubmission;

/**
 * 결과지 상태. DB에 저장하지 않고 최신 결과지와 최신 검수 이력으로 그때그때 계산한다(HEALTH 명세 2.1).
 */
public enum ReviewStatus {
    /** 추출 중 */
    EXTRACTING,
    /** 검수 대기 */
    PENDING_REVIEW,
    /** 검수 완료(승인) */
    APPROVED,
    /** 반려 */
    REJECTED;

    /**
     * 최신 결과지의 추출 단계와 그 결과지의 가장 최근 검수 이력으로 상태를 정한다.
     *
     * @param extractionStatus 최신 결과지의 추출 단계
     * @param latestAction     최신 결과지의 가장 최근 검수 처리(없으면 null). 재제출한 결과지는 이력이 없어 null이다.
     */
    public static ReviewStatus of(ExtractionStatus extractionStatus, ReviewAction latestAction) {
        if (!extractionStatus.isFinished()) {
            return EXTRACTING;
        }
        if (latestAction == ReviewAction.APPROVED) {
            return APPROVED;
        }
        if (latestAction == ReviewAction.REJECTED) {
            return REJECTED;
        }
        // 이력이 없거나 승인 취소(APPROVAL_REVOKED)면 다시 검수를 기다린다.
        return PENDING_REVIEW;
    }
}
