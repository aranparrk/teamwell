package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Refresh Token 생성·해시 단위 테스트. 스프링 없이 객체만 만들어 시험한다.
 */
class RefreshTokenProviderTest {

    private final RefreshTokenProvider provider = new RefreshTokenProvider(Duration.ofHours(8));

    @Test
    @DisplayName("UT-BE-AUTH-014 새 토큰은 매번 다르고 쿠키에 넣을 수 있는 43자 글자다")
    void createsRandomUrlSafeToken() {
        String first = provider.createToken();
        String second = provider.createToken();

        assertThat(first).isNotEqualTo(second);
        // 32바이트를 패딩 없는 Base64URL로 바꾸면 43자이고 A-Z a-z 0-9 - _ 만 쓴다.
        assertThat(first).hasSize(43).matches("[A-Za-z0-9_-]+");
    }

    @Test
    @DisplayName("UT-BE-AUTH-015 같은 토큰의 해시는 항상 같은 32바이트이고 다른 토큰과는 다르다")
    void hashIsStable32Bytes() {
        String token = provider.createToken();

        assertThat(provider.hash(token)).hasSize(32).isEqualTo(provider.hash(token));
        assertThat(provider.hash(token)).isNotEqualTo(provider.hash(provider.createToken()));
    }
}
