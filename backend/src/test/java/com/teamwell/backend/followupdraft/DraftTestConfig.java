package com.teamwell.backend.followupdraft;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 안내 초안·안내 발송 테스트에서 실제 AI·발송기 대신 가짜를 끼워 넣는다.
 */
@TestConfiguration
public class DraftTestConfig {

    @Bean
    @Primary
    public FakeDraftGenerator fakeDraftGenerator() {
        return new FakeDraftGenerator();
    }

    @Bean
    @Primary
    public FakeNotificationDispatcher fakeNotificationDispatcher() {
        return new FakeNotificationDispatcher();
    }
}
