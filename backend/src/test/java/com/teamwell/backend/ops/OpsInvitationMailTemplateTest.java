package com.teamwell.backend.ops;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OpsInvitationMailTemplateTest {

    @Test
    @DisplayName("UT-BE-OPS-044 초대 메일에 기업명·링크·한국 시간 만료 시각과 30분·1회 사용 안내가 들어간다")
    void containsRequiredGuides() {
        String expiresAt = OpsInvitationMailTemplate.formatExpiresAt(LocalDateTime.of(2026, 12, 24, 15, 30));

        String content = OpsInvitationMailTemplate.content(
                "테스트담당자", "테스트기업", "https://teamwell.test/invite?token=fake", expiresAt);

        assertThat(OpsInvitationMailTemplate.SUBJECT).isEqualTo("[TeamWell] 최초 인사 담당자 가입 초대");
        assertThat(content).contains("테스트기업", "https://teamwell.test/invite?token=fake",
                "2026-12-25 00:30 (한국 시간)", "한 번만 사용", "30분이 지나면");
    }
}
