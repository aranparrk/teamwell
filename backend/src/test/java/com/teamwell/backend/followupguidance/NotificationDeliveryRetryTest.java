package com.teamwell.backend.followupguidance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.teamwell.backend.followupdraft.DraftTestBase;
import tools.jackson.databind.JsonNode;

/**
 * 발송 실패 알림 다시 보내기(API-HEALTH-016) 테스트. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 * 같은 알림을 동시에 두 번 보내는 경우(UT-BE-HEALTH-169)는 커밋되는 데이터가 필요해서 따로 둔다.
 */
class NotificationDeliveryRetryTest extends DraftTestBase {

    private MvcTestResult retry(long notificationId, Boolean needsAdditionalExam) {
        String json = needsAdditionalExam == null ? "{}" : "{\"needsAdditionalExam\":" + needsAdditionalExam + "}";
        return post("/api/v1/notifications/" + notificationId + "/deliveries", json);
    }

    private String caseStatus(long caseId) {
        flush();
        return jdbc.queryForObject("SELECT status FROM follow_up_cases WHERE id = ?", String.class, caseId);
    }

    private int deliveryCount(long notificationId) {
        flush();
        return count("SELECT COUNT(*) FROM notification_deliveries WHERE notification_id = ?", notificationId);
    }

    private int notificationCount() {
        flush();
        return count("SELECT COUNT(*) FROM notifications");
    }

    private int additionalExamCount(long employeeId) {
        flush();
        return count("SELECT COUNT(*) FROM exam_assignments WHERE employee_id = ? AND exam_type = 'ADDITIONAL'",
                employeeId);
    }

    private boolean isAbsent(JsonNode node) {
        return node.isMissingNode() || node.isNull();
    }

    /** 발송에 실패한 사후관리 안내 하나. */
    private long failedGuidance(long caseId) {
        return insertFailedGuidance(caseId, insertDraft(caseId, null, true));
    }

    /** 결과지 반려 알림(검진 건에 연결). 만든 사람과 발송 결과를 고를 수 있다. */
    private long insertRejection(long assignmentId, Long createdByAccountId, String deliveryStatus) {
        jdbc.update("INSERT INTO notifications (exam_assignment_id, created_by_account_id, notification_type, title, "
                + "body) VALUES (?, ?, 'EXAM_REJECTED', '반려(가짜)', '사유(가짜)')", assignmentId, createdByAccountId);
        long notificationId = lastInsertId();
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status, failure_reason) "
                + "VALUES (?, ?, ?)", notificationId, deliveryStatus, "FAILED".equals(deliveryStatus) ? "실패(가짜)" : null);
        return notificationId;
    }

    @Test
    @DisplayName("UT-BE-HEALTH-145 관리 중 건의 실패한 안내를 다시 보내 성공하면 새 알림 없이 발송 기록만 한 줄 늘고 상태는 그대로다")
    void retryInProgressCaseSucceeds() {
        long caseId = openCase("IN_PROGRESS");
        long notificationId = failedGuidance(caseId);
        int notificationsBefore = notificationCount();

        MvcTestResult result = retry(notificationId, null);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        JsonNode data = body(result).path("data");
        assertThat(data.path("deliveryStatus").asString()).isEqualTo("SENT");
        assertThat(data.path("caseStatus").asString()).isEqualTo("IN_PROGRESS");
        assertThat(isAbsent(data.path("additionalExam"))).isTrue();
        assertThat(notificationCount()).isEqualTo(notificationsBefore);
        assertThat(deliveryCount(notificationId)).isEqualTo(2);
        assertThat(additionalExamCount(employee1Id)).isZero();
        assertThat(fakeDispatcher.calls).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-146 다시 보내기가 또 실패하면 실패 기록이 쌓이고 안내 전 건은 안내 전 그대로이며 추가검진도 없다")
    void retryFailsAgainKeepsPending() {
        long caseId = openCase("PENDING");
        long notificationId = failedGuidance(caseId);
        fakeDispatcher.fail = true;

        MvcTestResult result = retry(notificationId, true);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        JsonNode data = body(result).path("data");
        assertThat(data.path("deliveryStatus").asString()).isEqualTo("FAILED");
        assertThat(data.path("caseStatus").asString()).isEqualTo("PENDING");
        assertThat(isAbsent(data.path("additionalExam"))).isTrue();
        assertThat(deliveryCount(notificationId)).isEqualTo(2);
        assertThat(caseStatus(caseId)).isEqualTo("PENDING");
        assertThat(additionalExamCount(employee1Id)).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-147 안내 전 건의 처음 안내를 다시 보내 성공하면 처음 보낼 때와 같이 관리 중이 되고 추가검진·체크리스트 3개를 만든다")
    void retryFirstGuidanceBehavesLikeFirstSend() {
        long caseId = openCase("PENDING");
        long notificationId = failedGuidance(caseId);

        MvcTestResult result = retry(notificationId, true);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        JsonNode data = body(result).path("data");
        assertThat(data.path("deliveryStatus").asString()).isEqualTo("SENT");
        assertThat(data.path("caseStatus").asString()).isEqualTo("IN_PROGRESS");
        assertThat(caseStatus(caseId)).isEqualTo("IN_PROGRESS");
        assertThat(additionalExamCount(employee1Id)).isEqualTo(1);
        Map<String, Object> additional = jdbc.queryForMap(
                "SELECT id, round_no, source_follow_up_case_id, due_on FROM exam_assignments "
                        + "WHERE employee_id = ? AND exam_type = 'ADDITIONAL'", employee1Id);
        assertThat(((Number) additional.get("id")).longValue())
                .isEqualTo(data.path("additionalExam").path("assignmentId").longValue());
        assertThat(((Number) additional.get("source_follow_up_case_id")).longValue()).isEqualTo(caseId);
        assertThat(additional.get("due_on").toString()).isEqualTo(data.path("additionalExam").path("dueOn").asString());
        List<Object> items = jdbc.queryForList("SELECT item_text FROM follow_up_checklist_items "
                + "WHERE follow_up_case_id = ? ORDER BY sort_order", Object.class, caseId);
        assertThat(items).containsExactly("병원 예약하기", "확진검사 받기", "결과지 제출하기");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-148 병원 검사가 필요 없다고 하면 추가검진·체크리스트 없이 관리 중이 된다")
    void retryFirstGuidanceWithoutAdditionalExam() {
        long caseId = openCase("PENDING");
        long notificationId = failedGuidance(caseId);

        MvcTestResult result = retry(notificationId, false);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(body(result).path("data").path("caseStatus").asString()).isEqualTo("IN_PROGRESS");
        assertThat(isAbsent(body(result).path("data").path("additionalExam"))).isTrue();
        assertThat(caseStatus(caseId)).isEqualTo("IN_PROGRESS");
        assertThat(additionalExamCount(employee1Id)).isZero();
        assertThat(count("SELECT COUNT(*) FROM follow_up_checklist_items WHERE follow_up_case_id = ?", caseId))
                .isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-149 안내 전 건인데 병원 검사 여부가 없으면 400이고 발송하지도 기록하지도 않는다")
    void retryFirstGuidanceNeedsAnswer() {
        long caseId = openCase("PENDING");
        long notificationId = failedGuidance(caseId);

        MvcTestResult withoutBody = mvc.post().uri("/api/v1/notifications/" + notificationId + "/deliveries")
                .header("Authorization", "Bearer " + healthToken).exchange();
        MvcTestResult emptyBody = retry(notificationId, null);

        assertThat(withoutBody).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(emptyBody).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(errorCode(emptyBody)).isEqualTo("VALIDATION_FAILED");
        assertThat(deliveryCount(notificationId)).isEqualTo(1);
        assertThat(caseStatus(caseId)).isEqualTo("PENDING");
        assertThat(fakeDispatcher.calls).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-150 이미 성공한 안내는 다시 보낼 수 없어 409이고 발송기를 부르지 않는다")
    void retryAlreadySentIsConflict() {
        long caseId = openCase("IN_PROGRESS");
        long notificationId = insertGuidance(caseId, insertDraft(caseId, null, true), 1, false);

        MvcTestResult result = retry(notificationId, null);

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        assertThat(errorCode(result)).isEqualTo("INVALID_STATE");
        assertThat(deliveryCount(notificationId)).isEqualTo(1);
        assertThat(fakeDispatcher.calls).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-151 한 번 실패 뒤 다시 보내 성공한 안내를 또 보내면 409다")
    void retryAfterRetrySuccessIsConflict() {
        long caseId = openCase("IN_PROGRESS");
        long notificationId = failedGuidance(caseId);
        assertThat(retry(notificationId, null)).hasStatus(HttpStatus.CREATED);

        MvcTestResult second = retry(notificationId, null);

        assertThat(second).hasStatus(HttpStatus.CONFLICT);
        assertThat(deliveryCount(notificationId)).isEqualTo(2);
        assertThat(fakeDispatcher.calls).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-152 완료되었거나 취소된 사후관리 건의 안내는 다시 보낼 수 없어 409다")
    void retryClosedCaseIsConflict() {
        long completed = openCase("COMPLETED");
        long completedNotification = failedGuidance(completed);
        long canceledAssignment = employee2Assignment;
        long canceled = insertApprovedCase(canceledAssignment, employee2Id, employee2AccountId, "CANCELED");
        long canceledNotification = failedGuidance(canceled);

        for (long notificationId : new long[] {completedNotification, canceledNotification}) {
            MvcTestResult result = retry(notificationId, true);
            assertThat(result).hasStatus(HttpStatus.CONFLICT);
            assertThat(errorCode(result)).isEqualTo("INVALID_STATE");
            assertThat(deliveryCount(notificationId)).isEqualTo(1);
        }
        assertThat(fakeDispatcher.calls).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-153 실패한 결과지 반려 알림을 다시 보내면 같은 알림으로 성공하고 사후관리 상태는 없다")
    void retryRejectionNotification() {
        long notificationId = insertRejection(employee1Assignment, healthAccountId, "FAILED");
        int notificationsBefore = notificationCount();

        MvcTestResult result = retry(notificationId, null);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        JsonNode data = body(result).path("data");
        assertThat(data.path("deliveryStatus").asString()).isEqualTo("SENT");
        assertThat(isAbsent(data.path("caseStatus"))).isTrue();
        assertThat(isAbsent(data.path("additionalExam"))).isTrue();
        assertThat(notificationCount()).isEqualTo(notificationsBefore);
        assertThat(deliveryCount(notificationId)).isEqualTo(2);
        // 이미 성공한 반려 알림은 다시 보낼 수 없다.
        assertThat(retry(notificationId, null)).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-154 없는 알림, 다른 기업·퇴사 직원의 알림은 사후관리 안내든 반려든 404이고 발송하지 않는다")
    void retryHiddenNotificationsAreNotFound() {
        HiddenCases hidden = insertHiddenCases();
        long otherGuidance = failedGuidance(hidden.otherCase());
        long endedGuidance = failedGuidance(hidden.endedCase());
        long otherAssignment = jdbc.queryForObject("SELECT exam_assignment_id FROM follow_up_cases WHERE id = ?",
                Long.class, hidden.otherCase());
        long otherRejection = insertRejection(otherAssignment, healthAccountId, "FAILED");
        long endedRejection = insertRejection(employee2Assignment, healthAccountId, "FAILED");

        for (long notificationId : new long[] {otherGuidance, endedGuidance, otherRejection, endedRejection,
                999_999_999L}) {
            MvcTestResult result = retry(notificationId, true);
            assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(errorCode(result)).isEqualTo("RESOURCE_NOT_FOUND");
        }
        assertThat(fakeDispatcher.calls).isZero();
        assertThat(count("SELECT COUNT(*) FROM notification_deliveries WHERE notification_id IN (?, ?, ?, ?)",
                otherGuidance, endedGuidance, otherRejection, endedRejection)).isEqualTo(4);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-155 보건 담당자가 만들지 않은 알림(직원이 만듦, 만든 사람 없음, 다른 종류)은 404다")
    void retryNotCreatedByHealthManagerIsNotFound() {
        long caseId = openCase("IN_PROGRESS");
        long draftId = insertDraft(caseId, null, true);
        long byEmployee = insertRejection(employee1Assignment, employee1AccountId, "FAILED");
        long byNobody = insertRejection(employee1Assignment, null, "FAILED");
        jdbc.update("INSERT INTO notifications (follow_up_case_id, follow_up_draft_id, created_by_account_id, "
                + "notification_type, title, body) VALUES (?, ?, ?, 'FOLLOW_UP_GUIDANCE', '안내(가짜)', '본문(가짜)')",
                caseId, draftId, employee1AccountId);
        long guidanceByEmployee = lastInsertId();
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status, failure_reason) "
                + "VALUES (?, 'FAILED', '실패(가짜)')", guidanceByEmployee);
        // 보건 담당자가 만들었어도 다시 보내기 대상이 아닌 종류(검진 일정 안내).
        jdbc.update("INSERT INTO notifications (exam_assignment_id, created_by_account_id, notification_type, title, "
                + "body) VALUES (?, ?, 'EXAM_SCHEDULE', '일정(가짜)', '본문(가짜)')", employee1Assignment, healthAccountId);
        long otherType = lastInsertId();
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status, failure_reason) "
                + "VALUES (?, 'FAILED', '실패(가짜)')", otherType);

        for (long notificationId : new long[] {byEmployee, byNobody, guidanceByEmployee, otherType}) {
            assertThat(retry(notificationId, true)).hasStatus(HttpStatus.NOT_FOUND);
        }
        assertThat(fakeDispatcher.calls).isZero();
    }
}
