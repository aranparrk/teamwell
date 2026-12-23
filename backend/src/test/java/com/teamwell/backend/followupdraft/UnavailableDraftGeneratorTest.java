package com.teamwell.backend.followupdraft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.teamwell.backend.examsubmission.JudgmentCode;

/**
 * 기본 AI 호출 구현 테스트. AI 서비스가 연결되기 전에는 성공한 척하지 않고 항상 실패해야 한다(COM-07).
 */
class UnavailableDraftGeneratorTest {

    @Test
    @DisplayName("UT-BE-HEALTH-131 기본 AI 호출 구현은 항상 DraftGenerationException으로 실패하고 요청 내용을 메시지에 담지 않는다")
    void alwaysFails() {
        DraftGenerationRequest request = new DraftGenerationRequest(List.of(JudgmentCode.GENERAL_DISEASE_SUSPECTED),
                List.of());

        assertThatThrownBy(() -> new UnavailableDraftGenerator().generate(request, Duration.ofSeconds(60)))
                .isInstanceOf(DraftGenerationException.class)
                .satisfies(error -> assertThat(error.getMessage()).doesNotContain("GENERAL_DISEASE_SUSPECTED"));
    }
}
