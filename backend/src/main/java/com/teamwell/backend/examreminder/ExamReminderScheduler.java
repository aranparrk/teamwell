package com.teamwell.backend.examreminder;

import java.time.Instant;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 추가검진 자동 재안내를 1분마다 확인한다. 보낼 날짜와 시각은 {@link ExamReminderService}가 정한다.
 * 매분 확인하므로 9시에 서버가 꺼져 있었어도 켜진 뒤 같은 평일에 보낸다.
 */
@Component
public class ExamReminderScheduler {

    private final ExamReminderService examReminderService;

    public ExamReminderScheduler(ExamReminderService examReminderService) {
        this.examReminderService = examReminderService;
    }

    @Scheduled(cron = "${teamwell.exam-reminder.cron}", zone = "Asia/Seoul")
    public void sendAutomaticReminders() {
        examReminderService.sendAutomaticReminders(Instant.now());
    }
}
