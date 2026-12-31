package com.teamwell.backend.global.message;

import java.time.Duration;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.util.StringUtils;

/**
 * 문자를 어떻게 보낼지 서버가 켜질 때 하나로 정한다.
 * 솔라피 설정값 3개가 모두 있으면 실제로 보내고, 없으면 local은 로그에 출력하고 그 외 환경은 발송 실패로 처리한다.
 */
@Configuration
public class SmsSenderConfig {

    private static final Logger log = LoggerFactory.getLogger(SmsSenderConfig.class);

    @Bean
    SmsSender smsSender(
            Environment environment,
            @Value("${teamwell.sms.solapi.api-key}") String apiKey,
            @Value("${teamwell.sms.solapi.api-secret}") String apiSecret,
            @Value("${teamwell.sms.solapi.sender-number}") String senderNumber,
            @Value("${teamwell.sms.solapi.timeout}") Duration timeout
    ) {
        long filledCount = Stream.of(apiKey, apiSecret, senderNumber).filter(StringUtils::hasText).count();
        if (filledCount == 3) {
            log.info("문자 발송: 솔라피로 실제 발송합니다.");
            return new SolapiSmsSender(
                    SolapiSmsSender.BASE_URL, apiKey.trim(), apiSecret.trim(), senderNumber.trim(), timeout);
        }
        if (filledCount > 0) {
            log.warn("솔라피 설정값 3개(SOLAPI_API_KEY, SOLAPI_API_SECRET, SOLAPI_SENDER_NUMBER) 중 빈 것이 있어 "
                    + "문자를 실제로 보내지 않습니다.");
        }
        return environment.acceptsProfiles(Profiles.of("local")) ? new LocalSmsSender() : new UnavailableSmsSender();
    }
}
