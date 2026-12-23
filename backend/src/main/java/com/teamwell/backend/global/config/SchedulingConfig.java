package com.teamwell.backend.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 예약 실행(@Scheduled)은 여기 한 곳에서만 켠다(BE-26). */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
