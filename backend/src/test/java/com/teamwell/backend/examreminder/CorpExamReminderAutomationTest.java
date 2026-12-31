package com.teamwell.backend.examreminder;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamwell.backend.followupdraft.DraftTestBase;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class CorpExamReminderAutomationTest extends DraftTestBase {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    @Autowired
    private CorpExamReminderAutomationService automationService;

    @Test
    @DisplayName("UT-BE-CORP-108 정기검진 마감 D-14·D-7·D-1에 자동 독려를 보낸다")
    void sendsRemindersAtEachDueDateBoundary() {
        LocalDate today = LocalDate.now(SEOUL);
        setDueDate(employee1Assignment, today.plusDays(14));
        setDueDate(employee2Assignment, today.plusDays(7));
        setDueDate(healthAssignment, today.plusDays(1));

        automationService.sendDailyReminders(today);
        flush();

        assertThat(reminderCount()).isEqualTo(3);
        assertThat(fakeDispatcher.calls).isEqualTo(3);
        assertThat(jdbc.queryForList("SELECT n.created_by_account_id FROM notifications n "
                + "WHERE n.notification_type = 'EXAM_REMINDER'", Long.class))
                .containsOnlyNulls();
        assertThat(jdbc.queryForList("SELECT d.delivery_status FROM notification_deliveries d "
                + "JOIN notifications n ON n.id = d.notification_id WHERE n.notification_type = 'EXAM_REMINDER'",
                String.class)).containsOnly("SENT");
    }

    @Test
    @DisplayName("UT-BE-CORP-109 마감일 없는 대상, 퇴사자, 완료·제외 대상은 자동 독려하지 않는다")
    void skipsNullDueDateResignedCompletedAndExcludedEmployees() {
        LocalDate today = LocalDate.now(SEOUL);
        setDueDate(employee1Assignment, null);
        setDueDate(employee2Assignment, today.plusDays(14));
        endEmployee(employee2Id);
        setDueDate(healthAssignment, today.plusDays(7));
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'COMPLETED', "
                + "completed_at = UTC_TIMESTAMP() WHERE id = ?", healthAssignment);
        long excludedAssignment = additionalRegularAssignment(today.plusDays(1));
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'EXCLUDED' WHERE id = ?", excludedAssignment);

        automationService.sendDailyReminders(today);
        flush();

        assertThat(reminderCount()).isZero();
        assertThat(fakeDispatcher.calls).isZero();
    }

    @Test
    @DisplayName("UT-BE-CORP-110 같은 날 다시 실행해도 같은 대상 알림을 중복 생성하지 않는다")
    void doesNotCreateDuplicateReminderOnSameDay() {
        LocalDate today = LocalDate.now(SEOUL);
        setDueDate(employee1Assignment, today.plusDays(1));
        fakeDispatcher.fail = true;

        automationService.sendDailyReminders(today);
        automationService.sendDailyReminders(today);
        flush();

        assertThat(reminderCount()).isEqualTo(1);
        assertThat(fakeDispatcher.calls).isEqualTo(1);
        assertThat(jdbc.queryForList("SELECT d.delivery_status FROM notification_deliveries d "
                + "JOIN notifications n ON n.id = d.notification_id WHERE n.exam_assignment_id = ?",
                String.class, employee1Assignment)).containsExactly("FAILED");
    }

    private void setDueDate(long assignmentId, LocalDate dueOn) {
        jdbc.update("UPDATE exam_assignments SET due_on = ?, attendance_status = 'NOT_EXAMINED', "
                + "completed_at = NULL WHERE id = ?", dueOn, assignmentId);
    }

    private long additionalRegularAssignment(LocalDate dueOn) {
        jdbc.update("INSERT INTO employees (company_id, employee_no, name, department) "
                + "SELECT company_id, ?, '대상 제외(가짜)', '가짜팀' FROM employees WHERE id = ?",
                "CORP92-" + java.util.UUID.randomUUID().toString().substring(0, 8), employee1Id);
        long employeeId = lastInsertId();
        jdbc.update("INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no, due_on) "
                + "VALUES (?, ?, 'REGULAR', 1, ?)", employeeId, year, dueOn);
        return lastInsertId();
    }

    private int reminderCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE notification_type = 'EXAM_REMINDER'",
                Integer.class);
    }
}
