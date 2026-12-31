package com.teamwell.backend.global.message;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** 솔라피 설정값과 프로필에 따라 어떤 문자 발송 방식을 쓰는지 확인한다. 문자는 보내지 않는다. */
class SmsSenderConfigTest {

    private static final String KEY = "fake-api-key";
    private static final String SECRET = "fake-api-secret";
    private static final String NUMBER = "01011111111";

    @Test
    @DisplayName("UT-BE-COMMON-024 솔라피 설정값 3개가 모두 있으면 프로필과 상관없이 실제 발송을 쓴다")
    void usesSolapiWhenConfigured() {
        assertThat(createSender("local", KEY, SECRET, NUMBER)).isInstanceOf(SolapiSmsSender.class);
        assertThat(createSender("gmail", KEY, SECRET, NUMBER)).isInstanceOf(SolapiSmsSender.class);
    }

    @Test
    @DisplayName("UT-BE-COMMON-025 솔라피 설정값이 하나라도 비면 local은 로그 출력, 그 외 환경은 발송 실패를 쓴다")
    void keepsExistingSendersWhenNotConfigured() {
        String[][] incompleteSettings = {
                {"", "", ""}, {"", SECRET, NUMBER}, {KEY, " ", NUMBER}, {KEY, SECRET, ""}};

        for (String[] settings : incompleteSettings) {
            assertThat(createSender("local", settings)).isInstanceOf(LocalSmsSender.class);
            assertThat(createSender("gmail", settings)).isInstanceOf(UnavailableSmsSender.class);
        }
    }

    private SmsSender createSender(String profile, String... settings) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profile);
        return new SmsSenderConfig().smsSender(
                environment, settings[0], settings[1], settings[2], Duration.ofSeconds(5));
    }
}
