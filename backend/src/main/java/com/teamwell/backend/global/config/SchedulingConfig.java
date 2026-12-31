package com.teamwell.backend.global.config;

import org.springframework.boot.task.ThreadPoolTaskSchedulerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * 예약 작업(@Scheduled)을 켠다. @EnableScheduling은 이 클래스 한 곳에만 붙인다(BE-26).
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {

    /**
     * 예약 작업 전용 스케줄러. 설정값(spring.task.scheduling.*)을 그대로 쓴다.
     * 실시간 알림(WebSocket)이 자기 스케줄러를 등록하면 스프링 부트가 기본 스케줄러를 만들지 않아,
     * 예약 작업이 실시간 알림용 스케줄러를 같이 쓰게 된다. 서로 밀리지 않도록 직접 만든다.
     */
    @Bean
    public ThreadPoolTaskScheduler taskScheduler(ThreadPoolTaskSchedulerBuilder builder) {
        return builder.build();
    }
}
