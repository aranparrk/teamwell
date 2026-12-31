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

    // .env에 이름만 적고 값을 비우면 빈 글자가 넘어와 서버가 켜지지 않으므로 -(끔)로 바꾼다.
    @Scheduled(cron = "#{'${teamwell.health-content.cron}'.isBlank() ? '-' : '${teamwell.health-content.cron}'}",
            zone = "Asia/Seoul")
    public void sync() {
        healthContentSyncService.sync();
    }
}
