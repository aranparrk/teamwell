package com.teamwell.backend.examsubmission;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 결과지 상태 계산(HEALTH 명세 2.1 표)의 단위 테스트.
 */
class ReviewStatusTest {

    @Test
    @DisplayName("UT-BE-HEALTH-023 추출이 끝나지 않았으면 검수 이력과 관계없이 추출 중이다")
    void extractingWhileExtractionRuns() {
        assertThat(ReviewStatus.of(ExtractionStatus.PENDING, null)).isEqualTo(ReviewStatus.EXTRACTING);
        assertThat(ReviewStatus.of(ExtractionStatus.PROCESSING, ReviewAction.APPROVED))
                .isEqualTo(ReviewStatus.EXTRACTING);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-024 추출이 끝났고 이력이 없거나 승인 취소면 검수 대기다(추출 실패도 포함)")
    void pendingReviewWithoutDecision() {
        assertThat(ReviewStatus.of(ExtractionStatus.SUCCEEDED, null)).isEqualTo(ReviewStatus.PENDING_REVIEW);
        assertThat(ReviewStatus.of(ExtractionStatus.FAILED, null)).isEqualTo(ReviewStatus.PENDING_REVIEW);
        assertThat(ReviewStatus.of(ExtractionStatus.SUCCEEDED, ReviewAction.APPROVAL_REVOKED))
                .isEqualTo(ReviewStatus.PENDING_REVIEW);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-025 마지막 처리가 승인이면 검수 완료, 반려면 반려다")
    void decidedByLastAction() {
        assertThat(ReviewStatus.of(ExtractionStatus.SUCCEEDED, ReviewAction.APPROVED))
                .isEqualTo(ReviewStatus.APPROVED);
        assertThat(ReviewStatus.of(ExtractionStatus.SUCCEEDED, ReviewAction.REJECTED))
                .isEqualTo(ReviewStatus.REJECTED);
    }
}
