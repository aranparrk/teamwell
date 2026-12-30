package com.teamwell.backend.followup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class FollowUpCaseOffboardingTest {

    @Test
    @DisplayName("UT-BE-CORP-085 진행 중 사후관리는 퇴사 사유와 완료 시각을 기록하고 종료한다")
    void closesInProgressFollowUpForResignation() {
        FollowUpCase followUpCase = new FollowUpCase();
        ReflectionTestUtils.setField(followUpCase, "status", FollowUpStatus.IN_PROGRESS);
        ReflectionTestUtils.setField(followUpCase, "closureNote", "기존 메모");
        LocalDateTime endedAt = LocalDateTime.of(2026, 12, 30, 3, 0);

        followUpCase.closeForResignation(endedAt);

        assertThat(followUpCase.getStatus()).isEqualTo(FollowUpStatus.COMPLETED);
        assertThat(followUpCase.getClosureReason()).isEqualTo(ClosureReason.RESIGNED);
        assertThat(followUpCase.getClosureNote()).isNull();
        assertThat(followUpCase.getCompletedAt()).isEqualTo(endedAt);
    }

    @Test
    @DisplayName("UT-BE-CORP-086 안내 전 사후관리는 퇴사 사유와 완료 시각을 기록하고 종료한다")
    void closesPendingFollowUpForResignation() {
        FollowUpCase followUpCase = new FollowUpCase();
        ReflectionTestUtils.setField(followUpCase, "status", FollowUpStatus.PENDING);
        LocalDateTime endedAt = LocalDateTime.of(2026, 12, 30, 3, 0);

        followUpCase.closeForResignation(endedAt);

        assertThat(followUpCase.getStatus()).isEqualTo(FollowUpStatus.COMPLETED);
        assertThat(followUpCase.getClosureReason()).isEqualTo(ClosureReason.RESIGNED);
        assertThat(followUpCase.getCompletedAt()).isEqualTo(endedAt);
    }

    @Test
    @DisplayName("UT-BE-CORP-087 완료된 사후관리는 퇴사로 다시 종료할 수 없다")
    void rejectsAlreadyCompletedFollowUp() {
        FollowUpCase followUpCase = new FollowUpCase();
        ReflectionTestUtils.setField(followUpCase, "status", FollowUpStatus.COMPLETED);

        assertThatThrownBy(() -> followUpCase.closeForResignation(LocalDateTime.now()))
                .isInstanceOf(IllegalStateException.class);
        assertThat(followUpCase.getStatus()).isEqualTo(FollowUpStatus.COMPLETED);
    }
}
