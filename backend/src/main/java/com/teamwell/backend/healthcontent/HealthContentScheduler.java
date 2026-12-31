package com.teamwell.backend.healthcontent;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 건강정보 원문이 바뀌었는지 하루 한 번 확인한다. 질병관리청 이용 조건상 바뀐 원문은 반영해야 한다.
 * 설정이 비면 꺼진다. 여러 PC가 같은 저장소에 겹쳐 쓰지 않게 배포 서버에서만 켠다.
 */
@Component
public class HealthContentScheduler {

    private final HealthContentSyncService healthContentSyncService;

    public HealthContentScheduler(HealthContentSyncService healthContentSyncService) {
        this.healthContentSyncService = healthContentSyncService;
    }

    @Scheduled(cron = "${teamwell.health-content.cron}", zone = "Asia/Seoul")
    public void sync() {
        healthContentSyncService.sync();
    }
}
