package com.teamwell.backend.examsubmission;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 기다리는 결과지가 있는지 주기적으로 확인한다. 제출 직후 바로 읽지 않는 이유는 서버가 꺼졌다 켜져도
 * 남은 결과지를 이어서 처리하기 위해서다.
 */
@Component
public class ExtractionScheduler {

    private final ExtractionService extractionService;
    private volatile boolean interruptedRequeued;

    public ExtractionScheduler(ExtractionService extractionService) {
        this.extractionService = extractionService;
    }

    /**
     * 처음 한 번은 읽다가 멈춘 결과지를 대기로 되돌린 뒤 시작한다. 서버가 1대일 때만 맞는 방식이다.
     * 여러 대면 다른 서버가 읽는 중인 결과지까지 되돌린다.
     * 서버 시작 이벤트에서 하지 않는 이유는 테스트를 띄울 때도 돌아 개발용 DB를 건드리기 때문이다.
     */
    @Scheduled(cron = "${teamwell.extraction.cron}", zone = "Asia/Seoul")
    public void run() {
        if (!interruptedRequeued) {
            extractionService.requeueInterrupted();
            interruptedRequeued = true;
        }
        extractionService.processPending();
    }
}
