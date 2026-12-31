package com.teamwell.backend.examreminder;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamwell.backend.followupdraft.DraftTestBase;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class CorpExamReminderAutomationTest extends DraftTestBase {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDate FIXED_WEEKDAY = LocalDate.of(2027, 1, 4);

    @Autowired
    private CorpExamReminderAutomationService automationService;

    @Test
    @DisplayName("UT-BE-CORP-108 정기검진 마감 D-14·D-7·D-1에 자동 독려를 보낸다")
    void sendsRemindersAtEachDueDateBoundary() {
        LocalDate today = FIXED_WEEKDAY;
        setDueDate(employee1Assignment, today.plusDays(14));
        setDueDate(employee2Assignment, today.plusDays(7));
        setDueDate(healthAssignment, today.plusDays(1));

        automationService.processDate(today);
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
        LocalDate today = FIXED_WEEKDAY;
        setDueDate(employee1Assignment, null);
        setDueDate(employee2Assignment, today.plusDays(14));
        endEmployee(employee2Id);
        setDueDate(healthAssignment, today.plusDays(7));
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'COMPLETED', "
                + "completed_at = UTC_TIMESTAMP() WHERE id = ?", healthAssignment);
        long excludedAssignment = additionalRegularAssignment(today.plusDays(1));
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'EXCLUDED' WHERE id = ?", excludedAssignment);
        long pendingAssignment = additionalRegularAssignment(today.plusDays(7));
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'PENDING_CONFIRMATION', reported_exam_on = ? "
                + "WHERE id = ?", today, pendingAssignment);

        automationService.processDate(today);
        flush();

        assertThat(reminderCount()).isZero();
        assertThat(fakeDispatcher.calls).isZero();
    }

    @Test
    @DisplayName("UT-BE-CORP-110 같은 날 다시 실행해도 같은 대상 알림을 중복 생성하지 않는다")
    void doesNotCreateDuplicateReminderOnSameDay() {
        LocalDate today = FIXED_WEEKDAY;
        setDueDate(employee1Assignment, today.plusDays(1));
        fakeDispatcher.fail = true;

        automationService.processDate(today);
        jdbc.update("UPDATE notifications SET created_at = ? WHERE exam_assignment_id = ? "
                + "AND notification_type = 'EXAM_REMINDER' AND created_by_account_id IS NULL",
                fixedCreatedAt(today), employee1Assignment);
        automationService.processDate(today);
        flush();

        assertThat(reminderCount()).isEqualTo(1);
        assertThat(fakeDispatcher.calls).isEqualTo(1);
        assertThat(jdbc.queryForList("SELECT d.delivery_status FROM notification_deliveries d "
                + "JOIN notifications n ON n.id = d.notification_id WHERE n.exam_assignment_id = ?",
                String.class, employee1Assignment)).containsExactly("FAILED");
    }

    @Test
    @DisplayName("UT-BE-CORP-114 올해가 아닌 검진 연도의 마감 임박 대상도 자동 독려한다")
    void sendsReminderForPriorExamYear() {
        LocalDate today = FIXED_WEEKDAY;
        setDueDate(employee1Assignment, today.plusDays(1));
        jdbc.update("UPDATE exam_assignments SET exam_year = ? WHERE id = ?", year - 1, employee1Assignment);

        automationService.processDate(today);
        flush();

        assertThat(reminderCount()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT exam_year FROM exam_assignments WHERE id = ?", Integer.class,
                employee1Assignment)).isEqualTo(year - 1);
    }

    @Test
    @DisplayName("UT-BE-CORP-115 주말과 공휴일 독려는 다음 평일에 보내고 마감 후에는 보내지 않는다")
    void defersReminderToNextBusinessDayAndSkipsPastDueDate() {
        LocalDate sendDate = LocalDate.of(2027, 1, 4);
        LocalDate holiday = LocalDate.of(2027, 1, 1);
        jdbc.update("INSERT INTO holidays (holiday_on, name) VALUES (?, ?)", holiday, "테스트 공휴일");
        setDueDate(employee1Assignment, LocalDate.of(2027, 1, 15)); // D-14는 공휴일 1월 1일
        setDueDate(employee2Assignment, LocalDate.of(2027, 1, 3)); // D-1은 토요일, 연기하면 마감 뒤

        automationService.sendDailyReminders(sendDate.atTime(LocalTime.of(8, 59)).atZone(SEOUL).toInstant());
        assertThat(reminderCount()).isZero();
        automationService.sendDailyReminders(sendDate.atTime(LocalTime.of(9, 17)).atZone(SEOUL).toInstant());
        flush();

        assertThat(jdbc.queryForList("SELECT exam_assignment_id FROM notifications "
                + "WHERE notification_type = 'EXAM_REMINDER'", Long.class))
                .containsExactly(employee1Assignment);
        assertThat(fakeDispatcher.calls).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-CORP-116 수동 독려가 같은 날 있어도 자동 독려를 보낸다")
    void manualReminderDoesNotSuppressAutomaticReminder() {
        LocalDate today = FIXED_WEEKDAY;
        setDueDate(employee1Assignment, today.plusDays(1));
        jdbc.update("INSERT INTO notifications (exam_assignment_id, created_by_account_id, notification_type, title, body, created_at) "
                + "VALUES (?, ?, 'EXAM_REMINDER', '수동 독려', '검진을 완료해 주세요', ?)",
                employee1Assignment, accountId(HR_EMAIL), fixedCreatedAt(today));

        automationService.processDate(today);
        jdbc.update("UPDATE notifications SET created_at = ? WHERE exam_assignment_id = ? "
                + "AND notification_type = 'EXAM_REMINDER' AND created_by_account_id IS NULL",
                fixedCreatedAt(today), employee1Assignment);
        automationService.processDate(today);
        flush();

        assertThat(reminderCount()).isEqualTo(2);
        assertThat(fakeDispatcher.calls).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE exam_assignment_id = ? "
                + "AND notification_type = 'EXAM_REMINDER' AND created_by_account_id IS NULL", Integer.class,
                employee1Assignment)).isEqualTo(1);
    }

    private void setDueDate(long assignmentId, LocalDate dueOn) {
        jdbc.update("UPDATE exam_assignments SET due_on = ?, attendance_status = 'NOT_EXAMINED', "
                + "completed_at = NULL WHERE id = ?", dueOn, assignmentId);
    }

    private LocalDateTime fixedCreatedAt(LocalDate date) {
        return date.atStartOfDay(SEOUL).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime().plusHours(1);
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
