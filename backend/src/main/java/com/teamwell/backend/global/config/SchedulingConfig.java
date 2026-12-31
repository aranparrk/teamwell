package com.teamwell.backend.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 예약 작업(@Scheduled)을 켠다. @EnableScheduling은 이 클래스 한 곳에만 붙인다(BE-26).
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
