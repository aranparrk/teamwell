package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 인증번호 생성과 변환 테스트. 스프링과 DB 없이 돈다.
 */
class SmsCodeProviderTest {

    private static final String PHONE = "01000009876";

    private final SmsCodeProvider provider = new SmsCodeProvider("test-only-fake-secret");

    @Test
    @DisplayName("UT-BE-AUTH-044 인증번호는 숫자 6자리이고, 변환한 값은 번호와 전화번호가 모두 같을 때만 같다")
    void createsSixDigitCodeAndHash() {
        for (int i = 0; i < 1000; i++) {
            assertThat(provider.createCode()).matches("[0-9]{6}");
        }

        byte[] hash = provider.hash(PHONE, "000042");
        assertThat(hash).hasSize(32).isEqualTo(provider.hash(PHONE, "000042"));
        assertThat(hash).isNotEqualTo(provider.hash(PHONE, "000043"));
        assertThat(hash).isNotEqualTo(provider.hash("01000009877", "000042"));
    }
}
