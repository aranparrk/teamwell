package com.teamwell.backend.followupguidance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 안내문 이름 자리표시 치환 테스트. 이름은 명백한 가짜다(COM-08).
 */
class GuidanceBodyRendererTest {

    @Test
    @DisplayName("UT-BE-HEALTH-127 자리표시를 모두 직원 이름으로 바꾸고, 자리표시가 없으면 본문을 그대로 돌려준다")
    void replacesPlaceholder() {
        assertThat(GuidanceBodyRenderer.render("{employeeName}님, 안녕하세요. {employeeName}님께 안내드립니다.", "테스트직원"))
                .isEqualTo("테스트직원님, 안녕하세요. 테스트직원님께 안내드립니다.");
        assertThat(GuidanceBodyRenderer.render("자리표시 없는 안내문", "테스트직원")).isEqualTo("자리표시 없는 안내문");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-128 이름이나 본문에 $·역슬래시·중괄호가 있어도 글자 그대로 바꾸고 다시 바꾸지 않는다")
    void literalReplacement() {
        assertThat(GuidanceBodyRenderer.render("안녕 {employeeName}님 $1 {other} \\n", "가$1\\나{x}"))
                .isEqualTo("안녕 가$1\\나{x}님 $1 {other} \\n");
        // 이름 안의 자리표시는 한 번만 바꾸므로 다시 바뀌지 않는다.
        assertThat(GuidanceBodyRenderer.render("{employeeName}", "{employeeName}")).isEqualTo("{employeeName}");
    }
}
