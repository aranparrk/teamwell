package com.teamwell.backend.ops;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OpsInvitationMailTemplateTest {

    private static final String LINK = "https://teamwell.test/invite?token=fake";

    @Test
    @DisplayName("UT-BE-OPS-044 초대 메일에 기업명·가입하기 버튼·링크·한국 시간 만료 시각과 1회 사용 안내가 들어간다")
    void containsRequiredGuides() {
        String expiresAt = OpsInvitationMailTemplate.formatExpiresAt(LocalDateTime.of(2026, 12, 24, 15, 30));

        String content = OpsInvitationMailTemplate.content("테스트담당자", "테스트기업", LINK, expiresAt);

        assertThat(OpsInvitationMailTemplate.subject("테스트기업"))
                .isEqualTo("[TEAM·WELL] 테스트기업 인사 담당자 가입 안내");
        assertThat(content)
                .contains("안녕하세요, 테스트담당자님.", "<strong>테스트기업</strong>의 인사 담당자로 초대되었습니다.",
                        "<strong>2026-12-25 00:30까지</strong> 한 번만 사용할 수 있습니다.")
                .containsPattern("<a href=\"" + Pattern.quote(LINK) + "\"[^>]*>가입하기</a>")
                .contains(">" + LINK + "</a>")
                .doesNotContain("TeamWell");
    }

    @Test
    @DisplayName("UT-BE-OPS-046 기업명과 담당자명의 HTML 특수문자를 이스케이프한다")
    void escapesHtmlSpecialCharacters() {
        String content = OpsInvitationMailTemplate.content(
                "<b>담당자</b>", "A&B \"테스트\" <script>", LINK, "2026-12-25 00:30");

        assertThat(content)
                .contains("&lt;b&gt;담당자&lt;/b&gt;", "A&amp;B &quot;테스트&quot; &lt;script&gt;")
                .doesNotContain("<b>", "<script>");
        // 제목은 HTML이 아니라서 그대로 두고, 메일 헤더를 깨뜨리는 줄바꿈만 없앤다.
        assertThat(OpsInvitationMailTemplate.subject("A&B\r\n테스트"))
                .isEqualTo("[TEAM·WELL] A&B 테스트 인사 담당자 가입 안내");
    }
}
