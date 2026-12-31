package com.teamwell.backend.examreminder;

import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 매일 오전 9시 서울 시간으로 정기검진 마감 임박 미수검자를 확인한다. */
@Component
public class CorpExamReminderScheduler {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final CorpExamReminderAutomationService automationService;

    public CorpExamReminderScheduler(CorpExamReminderAutomationService automationService) {
        this.automationService = automationService;
    }

    @Scheduled(cron = "${teamwell.corp-exam-reminder.cron}", zone = "Asia/Seoul")
    public void sendDailyReminders() {
        automationService.sendDailyReminders(LocalDate.now(SEOUL));
    }
}
