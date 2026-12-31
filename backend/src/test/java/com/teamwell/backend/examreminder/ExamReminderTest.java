package com.teamwell.backend.examreminder;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.teamwell.backend.followupdraft.DraftTestBase;
import tools.jackson.databind.JsonNode;

/**
 * 추가검진 미제출 재안내(API-HEALTH-019와 자동 알림) 테스트. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 * 자동 알림은 예약 실행을 끄고, 시각을 정해 직접 부른다.
 */
class ExamReminderTest extends DraftTestBase {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    // 앞으로 돌아오는 월요일. 이 날을 "자동 알림을 보내는 오늘"로 삼는다.
    private static final LocalDate MONDAY =
            LocalDate.now(SEOUL).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
    // 직접 다시 알리기는 실제 오늘을 쓰므로, 지난 기한과 남은 기한도 실제 오늘을 기준으로 만든다.
    private static final LocalDate OVERDUE = LocalDate.now(SEOUL).minusDays(3);

    @Autowired
    private ExamReminderService examReminderService;

    // JDBC로 바꾼 건 상태를 다시 읽게 하려고 JPA가 기억한 값을 비운다.
    @Autowired
    private EntityManager entityManager;

    private void runAt(LocalDate date, int hour, int minute) {
        flush();
        examReminderService.sendAutomaticReminders(date.atTime(hour, minute).atZone(SEOUL).toInstant());
        flush();
    }

    private MvcTestResult remind(long assignmentId) {
        flush();
        MvcTestResult result = mvc.post().uri("/api/v1/exam-assignments/" + assignmentId + "/reminders")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + healthToken).exchange();
        flush();
        return result;
    }

    private long additionalExam(long caseId, long employeeId, LocalDate dueOn) {
        jdbc.update("INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no, "
                + "source_follow_up_case_id, due_on) SELECT ?, exam_year, 'ADDITIONAL', 1, id_case, ? FROM "
                + "(SELECT a.exam_year, c.id AS id_case FROM follow_up_cases c "
                + "JOIN exam_assignments a ON a.id = c.exam_assignment_id WHERE c.id = ?) src",
                employeeId, dueOn, caseId);
        return lastInsertId();
    }

    private long overdueExam() {
        return additionalExam(openCase("IN_PROGRESS"), employee1Id, OVERDUE);
    }

    private long submit(long assignmentId, String reviewAction) {
        long submissionId = insertSubmission(assignmentId, employee1AccountId, "2026-12-01 01:00:00",
                "SUCCEEDED", "2026-11-20");
        if (reviewAction != null) {
            insertReview(submissionId, reviewAction);
        }
        return submissionId;
    }

    private List<Map<String, Object>> reminders(long assignmentId) {
        return jdbc.queryForList("SELECT id, created_by_account_id, title, body FROM notifications "
                + "WHERE exam_assignment_id = ? AND notification_type = 'EXAM_REMINDER' ORDER BY id", assignmentId);
    }

    private List<String> deliveries(long assignmentId) {
        return jdbc.queryForList("SELECT d.delivery_status FROM notification_deliveries d "
                + "JOIN notifications n ON n.id = d.notification_id WHERE n.exam_assignment_id = ? "
                + "AND n.notification_type = 'EXAM_REMINDER' ORDER BY d.id", String.class, assignmentId);
    }

    private void assertConflict(long assignmentId) {
        MvcTestResult result = remind(assignmentId);
        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        assertThat(errorCode(result)).isEqualTo("INVALID_STATE");
        assertThat(reminders(assignmentId)).isEmpty();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-210 기한이 지난 미제출 직원에게 다시 알리면 201이고 알림과 발송 기록이 남는다")
    void remindOverdueEmployee() {
        long assignmentId = overdueExam();

        MvcTestResult result = remind(assignmentId);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        JsonNode data = body(result).path("data");
        assertThat(data.path("deliveryStatus").asString()).isEqualTo("SENT");
        Map<String, Object> reminder = reminders(assignmentId).getFirst();
        assertThat(((Number) reminder.get("id")).longValue()).isEqualTo(data.path("notificationId").longValue());
        assertThat(((Number) reminder.get("created_by_account_id")).longValue()).isEqualTo(healthAccountId);
        String name = jdbc.queryForObject("SELECT name FROM employees WHERE id = ?", String.class, employee1Id);
        assertThat((String) reminder.get("body")).startsWith(name + " 님, ")
                .contains("(%02d월 %02d일)이 지났어요".formatted(OVERDUE.getMonthValue(), OVERDUE.getDayOfMonth()));
        assertThat(deliveries(assignmentId)).containsExactly("SENT");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-211 기한 전(당일 포함)이거나 이미 냈으면 409이고, 낸 건에는 자동 알림도 없다")
    void notDueOrSubmittedExamIsNotReminded() {
        long notDue = additionalExam(openCase("IN_PROGRESS"), employee1Id, LocalDate.now(SEOUL));
        assertConflict(notDue);

        long submittedCase = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "IN_PROGRESS");
        long submitted = additionalExam(submittedCase, employee2Id, OVERDUE);
        insertSubmission(submitted, employee2AccountId, "2026-12-01 01:00:00", "SUCCEEDED", "2026-11-20");
        assertConflict(submitted);
        runAt(MONDAY, 9, 0);
        assertThat(reminders(submitted)).isEmpty();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-221 반려된 뒤 다시 내지 않은 직원에게는 자동 알림은 없고 직접 다시 알리기는 보낼 수 있다")
    void rejectedExamIsRemindedOnlyManually() {
        long assignmentId = overdueExam();
        submit(assignmentId, "REJECTED");

        runAt(MONDAY, 9, 0);
        assertThat(reminders(assignmentId)).isEmpty();

        assertThat(remind(assignmentId)).hasStatus(HttpStatus.CREATED);
        assertThat(deliveries(assignmentId)).containsExactly("SENT");

        // 반려 뒤 다시 냈으면 최신 결과지를 따라 보낼 수 없다.
        insertSubmission(assignmentId, employee1AccountId, "2026-12-02 01:00:00", "SUCCEEDED", "2026-11-20");
        assertThat(remind(assignmentId)).hasStatus(HttpStatus.CONFLICT);
        assertThat(reminders(assignmentId)).hasSize(1);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-222 완료되었거나 취소된 건은 409이고 자동 알림도 없다")
    void closedCaseIsNotReminded() {
        long completed = additionalExam(openCase("COMPLETED"), employee1Id, OVERDUE);
        long canceledCase = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "CANCELED");
        long canceled = additionalExam(canceledCase, employee2Id, OVERDUE);

        assertConflict(completed);
        assertConflict(canceled);
        runAt(MONDAY, 9, 0);
        assertThat(reminders(completed)).isEmpty();
        assertThat(reminders(canceled)).isEmpty();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-212 없는 건·정기검진·퇴사자·다른 기업의 건은 404다")
    void hiddenAssignmentsAreNotFound() {
        long otherAssignment = insertOtherCompanyAssignment();
        long otherEmployee = jdbc.queryForObject("SELECT employee_id FROM exam_assignments WHERE id = ?",
                Long.class, otherAssignment);
        long otherCase = insertApprovedCase(otherAssignment, otherEmployee, employee1AccountId, "IN_PROGRESS");
        long other = additionalExam(otherCase, otherEmployee, OVERDUE);
        long endedCase = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "IN_PROGRESS");
        long ended = additionalExam(endedCase, employee2Id, OVERDUE);
        endEmployee(employee2Id);

        for (long assignmentId : new long[] {999_999_999L, employee1Assignment, ended, other}) {
            MvcTestResult result = remind(assignmentId);
            assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(errorCode(result)).isEqualTo("RESOURCE_NOT_FOUND");
        }
        assertThat(fakeDispatcher.calls).isZero();
        runAt(MONDAY, 9, 0);
        assertThat(reminders(ended)).isEmpty();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-213 로그인하지 않으면 401, 보건 담당자가 아니면 403이다")
    void onlyHealthManagerCanRemind() {
        long assignmentId = overdueExam();
        String uri = "/api/v1/exam-assignments/" + assignmentId + "/reminders";

        assertThat(mvc.post().uri(uri)).hasStatus(HttpStatus.UNAUTHORIZED);
        for (String email : new String[] {"employee1@teamwell.test", "hr@teamwell.test"}) {
            assertThat(mvc.post().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + login(email)))
                    .hasStatus(HttpStatus.FORBIDDEN);
        }
        assertThat(reminders(assignmentId)).isEmpty();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-223 자동 알림은 평일 9시 전과 주말·공휴일에는 보내지 않고 9시부터 보낸다")
    void automaticReminderWaitsForBusinessHours() {
        long assignmentId = additionalExam(openCase("IN_PROGRESS"), employee1Id, MONDAY.minusDays(5));
        LocalDate tuesday = MONDAY.plusDays(1);
        jdbc.update("INSERT INTO holidays (holiday_on, name, fetched_at) VALUES (?, '휴일(가짜)', UTC_TIMESTAMP()) "
                + "ON DUPLICATE KEY UPDATE name = VALUES(name)", MONDAY);

        runAt(MONDAY.minusDays(2), 9, 0);
        runAt(MONDAY.minusDays(1), 9, 0);
        runAt(MONDAY, 9, 0);
        runAt(tuesday, 8, 59);
        assertThat(reminders(assignmentId)).isEmpty();

        runAt(tuesday, 9, 0);
        assertThat(reminders(assignmentId)).hasSize(1);
        assertThat(reminders(assignmentId).getFirst().get("created_by_account_id")).isNull();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-224 자동 알림은 기한 당일에는 없고 다음 평일에 한 번만 보낸다")
    void automaticReminderIsSentOnce() {
        long assignmentId = additionalExam(openCase("IN_PROGRESS"), employee1Id, MONDAY);

        runAt(MONDAY, 9, 0);
        assertThat(reminders(assignmentId)).isEmpty();

        runAt(MONDAY.plusDays(1), 9, 0);
        runAt(MONDAY.plusDays(1), 9, 1);
        runAt(MONDAY.plusDays(2), 9, 0);
        assertThat(reminders(assignmentId)).hasSize(1);
        assertThat(deliveries(assignmentId)).containsExactly("SENT");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-225 실패한 자동 알림은 같은 알림으로 3번까지만 다시 보낸다")
    void automaticReminderRetriesThreeTimes() {
        long assignmentId = overdueExam();
        fakeDispatcher.fail = true;

        for (int minute = 0; minute < 6; minute++) {
            runAt(MONDAY, 9, minute);
        }

        assertThat(reminders(assignmentId)).hasSize(1);
        assertThat(deliveries(assignmentId)).containsExactly("FAILED", "FAILED", "FAILED", "FAILED");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-226 직접 보낸 재안내가 있어도 자동 알림은 한 번 보낸다")
    void manualReminderDoesNotReplaceAutomatic() {
        long assignmentId = overdueExam();
        assertThat(remind(assignmentId)).hasStatus(HttpStatus.CREATED);

        runAt(MONDAY, 9, 0);

        assertThat(reminders(assignmentId)).hasSize(2);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-227 실패한 재안내는 016으로 다시 보낼 수 있고, 결과지를 냈거나 건이 닫히면 409다")
    void retryFailedReminderChecksCurrentState() {
        long caseId = openCase("IN_PROGRESS");
        long assignmentId = additionalExam(caseId, employee1Id, OVERDUE);
        fakeDispatcher.fail = true;
        long notificationId = body(remind(assignmentId)).path("data").path("notificationId").longValue();
        fakeDispatcher.fail = false;
        String uri = "/api/v1/notifications/" + notificationId + "/deliveries";

        jdbc.update("UPDATE follow_up_cases SET status = 'COMPLETED', closure_reason = 'CONFIRMED', "
                + "completed_at = UTC_TIMESTAMP() WHERE id = ?", caseId);
        entityManager.clear();
        assertThat(post(uri, "{}")).hasStatus(HttpStatus.CONFLICT);

        jdbc.update("UPDATE follow_up_cases SET status = 'IN_PROGRESS', closure_reason = NULL, "
                + "completed_at = NULL WHERE id = ?", caseId);
        entityManager.clear();
        long submissionId = submit(assignmentId, null);
        assertThat(post(uri, "{}")).hasStatus(HttpStatus.CONFLICT);

        // 반려 뒤에는 직접 보내는 것이므로 다시 보낼 수 있다.
        insertReview(submissionId, "REJECTED");
        assertThat(post(uri, "{}")).hasStatus(HttpStatus.CREATED);
        flush();
        assertThat(deliveries(assignmentId)).containsExactly("FAILED", "SENT");
    }
}
