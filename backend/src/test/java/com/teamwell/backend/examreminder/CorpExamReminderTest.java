package com.teamwell.backend.examreminder;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamwell.backend.followup.FollowUpTestBase;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** 기업 인사 담당자의 검진 독려 발송과 발송 이력을 확인한다. */
class CorpExamReminderTest extends FollowUpTestBase {

    private MvcTestResult send(List<Long> assignmentIds, String token) {
        return mvc.post().uri("/api/v1/exam-reminders")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("assignmentIds", assignmentIds)))
                .exchange();
    }

    @Test
    @DisplayName("UT-BE-CORP-098 인사 담당자가 선택한 올해 미수검 재직자에게 검진 독려 알림을 보낸다")
    void sendsReminderToEligibleEmployees() {
        MvcTestResult result = send(List.of(employee1Assignment, employee2Assignment), login(HR_EMAIL));

        assertThat(result).hasStatus(HttpStatus.CREATED);
        JsonNode data = body(result).path("data");
        assertThat(data.path("requestedCount").intValue()).isEqualTo(2);
        assertThat(data.path("sentCount").intValue()).isEqualTo(2);
        assertThat(data.path("failedCount").intValue()).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications "
                + "WHERE notification_type = 'EXAM_REMINDER' AND created_by_account_id = ?", Integer.class,
                accountId(HR_EMAIL))).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications "
                + "WHERE notification_type = 'EXAM_REMINDER' AND body LIKE '%GENERAL_DISEASE%'", Integer.class))
                .isZero();
    }

    @Test
    @DisplayName("UT-BE-CORP-099 완료했거나 회사 범위 밖인 검진 건은 보내지 않고 실패 수에 포함한다")
    void countsIneligibleAssignmentsAsFailed() {
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'COMPLETED', completed_at = UTC_TIMESTAMP() "
                + "WHERE id = ?", employee1Assignment);

        MvcTestResult result = send(List.of(employee1Assignment, 999999L), login(HR_EMAIL));

        assertThat(result).hasStatus(HttpStatus.CREATED);
        JsonNode data = body(result).path("data");
        assertThat(data.path("sentCount").intValue()).isZero();
        assertThat(data.path("failedCount").intValue()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications "
                + "WHERE notification_type = 'EXAM_REMINDER'", Integer.class)).isZero();
    }

    @Test
    @DisplayName("UT-BE-CORP-100 발송 이력에 발송 상태, 실패 사유, 열람 시각과 자동 발송 여부를 표시한다")
    void listsDeliveryAndReadHistory() {
        jdbc.update("INSERT INTO notifications (exam_assignment_id, created_by_account_id, notification_type, "
                + "title, body, read_at) VALUES (?, ?, 'EXAM_REMINDER', '검진 안내(가짜)', '본문(가짜)', UTC_TIMESTAMP())",
                employee1Assignment, accountId(HR_EMAIL));
        long manualNotificationId = lastInsertId();
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status, failure_reason) "
                + "VALUES (?, 'FAILED', '전달 실패(가짜)')", manualNotificationId);

        jdbc.update("INSERT INTO notifications (exam_assignment_id, notification_type, title, body) "
                + "VALUES (?, 'EXAM_REMINDER', '검진 안내(가짜)', '본문(가짜)')", employee2Assignment);
        long automaticNotificationId = lastInsertId();
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status) "
                + "VALUES (?, 'SENT')", automaticNotificationId);

        MvcTestResult result = get("/api/v1/exam-reminders?page=0&size=10", login(HR_EMAIL));

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode items = body(result).path("data").path("items");
        assertThat(items.size()).isEqualTo(2);
        JsonNode manual = findByNotificationId(items, manualNotificationId);
        assertThat(manual.path("deliveryStatus").asString()).isEqualTo("FAILED");
        assertThat(manual.path("failureReason").asString()).isEqualTo("전달 실패(가짜)");
        assertThat(manual.path("readAt").asString()).endsWith("Z");
        assertThat(manual.path("automatic").booleanValue()).isFalse();
        JsonNode automatic = findByNotificationId(items, automaticNotificationId);
        assertThat(automatic.path("automatic").booleanValue()).isTrue();
        assertThat(automatic.path("readAt").isNull()).isTrue();
    }

    @Test
    @DisplayName("UT-BE-CORP-101 인사 담당자가 아니면 검진 독려 발송과 이력을 볼 수 없다")
    void restrictsReminderApiToCompanyAdmins() {
        assertThat(send(List.of(employee1Assignment), healthToken)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get("/api/v1/exam-reminders", login(EMPLOYEE1_EMAIL))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri("/api/v1/exam-reminders").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private JsonNode findByNotificationId(JsonNode items, long notificationId) {
        for (JsonNode item : items) {
            if (item.path("notificationId").longValue() == notificationId) {
                return item;
            }
        }
        throw new AssertionError("Expected notification was not returned");
    }
}
