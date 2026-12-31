package com.teamwell.backend.healthcontent;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.teamwell.backend.global.ai.AiServiceRestClient;

/**
 * AI 서비스에 건강정보를 다시 받아 저장하게 한다. 받기·저장은 AI 서비스가 하고 여기서는 결과만 남긴다.
 */
@Service
public class HealthContentSyncService {

    private static final Logger log = LoggerFactory.getLogger(HealthContentSyncService.class);

    // AI 서비스는 4분이 지나면 남은 것을 실패로 적고 답하므로 그보다 길게 기다린다.
    private static final Duration TIMEOUT = Duration.ofMinutes(5);

    private final RestClient restClient;

    public HealthContentSyncService(@Value("${teamwell.ai.base-url}") String baseUrl,
            @Value("${teamwell.ai.service-token}") String serviceToken) {
        this.restClient = AiServiceRestClient.create(baseUrl, serviceToken, TIMEOUT);
    }

    /** 실패해도 예외를 던지지 않고 경고 로그를 남긴다. 다음 예약 때 다시 시도한다. */
    public void sync() {
        HealthContentSyncResult result;
        try {
            result = restClient.post()
                    .uri("/internal/health-contents/sync")
                    .retrieve()
                    .body(HealthContentSyncResult.class);
        } catch (RestClientException e) {
            log.warn("건강정보 동기화를 하지 못했습니다: {}", e.getMessage());
            return;
        }
        if (!result.failed().isEmpty()) {
            log.warn("건강정보 동기화에서 {}건이 실패했습니다: {}", result.failed().size(), result.failed());
        }
        log.info("건강정보 동기화: 확인 {}, 추가 {}, 사용 안 함 {}, 그대로 {}",
                result.checked(), result.added(), result.deactivated(), result.unchanged());
    }
}
