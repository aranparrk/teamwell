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
        return send(Map.of("notificationType", "EXAM_REMINDER", "assignmentIds", assignmentIds), token);
    }

    private MvcTestResult send(Map<String, Object> request, String token) {
        return mvc.post().uri("/api/v1/exam-notifications")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
                .exchange();
    }

    @Test
    @DisplayName("UT-BE-CORP-098 인사 담당자가 선택한 올해 미수검 재직자에게 검진 독려 알림을 보낸다")
    void sendsReminderToEligibleEmployees() {
        MvcTestResult result = send(List.of(employee1Assignment, employee2Assignment), login(HR_EMAIL));

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = body(result).path("data");
        assertThat(data.path("requestedCount").intValue()).isEqualTo(2);
        assertThat(data.path("sentCount").intValue()).isEqualTo(2);
        assertThat(data.path("failedCount").intValue()).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications "
                + "WHERE notification_type = 'EXAM_REMINDER' AND created_by_account_id = ?", Integer.class,
                accountId(HR_EMAIL))).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT body FROM notifications WHERE exam_assignment_id = ? "
                + "AND notification_type = 'EXAM_REMINDER'", String.class, employee1Assignment))
                .isEqualTo("올해 건강검진 대상입니다. 검진 마감일 전까지 검진을 완료해 주세요.");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications "
                + "WHERE notification_type = 'EXAM_REMINDER' AND body LIKE '%GENERAL_DISEASE%'", Integer.class))
                .isZero();

        long allEligible = jdbc.queryForObject("SELECT COUNT(*) FROM exam_assignments a JOIN employees e "
                + "ON e.id = a.employee_id WHERE e.company_id = ? AND e.ended_at IS NULL AND a.exam_year = ? "
                + "AND a.exam_type = 'REGULAR' AND a.round_no = 1 AND a.attendance_status = 'NOT_EXAMINED'",
                Long.class, companyId(), year);
        MvcTestResult allResult = send(Map.of("notificationType", "EXAM_REMINDER", "allNotExamined", true),
                login(HR_EMAIL));
        JsonNode allData = body(allResult).path("data");
        assertThat(allResult).hasStatus(HttpStatus.OK);
        assertThat(allData.path("requestedCount").longValue()).isEqualTo(allEligible);
        assertThat(allData.path("sentCount").longValue()).isEqualTo(allEligible);
    }

    @Test
    @DisplayName("UT-BE-CORP-099 완료했거나 회사 범위 밖인 검진 건은 보내지 않고 실패 수에 포함한다")
    void countsIneligibleAssignmentsAsFailed() {
        long otherCompanyAssignment = insertOtherCompanyAssignment();
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'COMPLETED', completed_at = UTC_TIMESTAMP() "
                + "WHERE id = ?", employee1Assignment);

        MvcTestResult result = send(List.of(employee1Assignment, otherCompanyAssignment), login(HR_EMAIL));

        assertThat(result).hasStatus(HttpStatus.OK);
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

        String today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).toString();
        MvcTestResult result = get("/api/v1/exam-notifications/history?employeeId=" + employee1Id
                + "&notificationType=EXAM_REMINDER&deliveryStatus=FAILED&startDate=" + today
                + "&endDate=" + today + "&page=0&size=10", login(HR_EMAIL));

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode items = body(result).path("data").path("items");
        assertThat(items.size()).isEqualTo(1);
        JsonNode manual = findByNotificationId(items, manualNotificationId);
        assertThat(manual.path("notificationType").asString()).isEqualTo("EXAM_REMINDER");
        assertThat(manual.path("title").asString()).isEqualTo("검진 안내(가짜)");
        assertThat(manual.path("deliveryStatus").asString()).isEqualTo("FAILED");
        assertThat(manual.path("failureReason").asString()).isEqualTo("전달 실패(가짜)");
        assertThat(manual.path("readAt").asString()).endsWith("Z");
        assertThat(manual.path("automatic").booleanValue()).isFalse();
        JsonNode allItems = body(get("/api/v1/exam-notifications/history?page=0&size=10", login(HR_EMAIL)))
                .path("data").path("items");
        JsonNode automatic = findByNotificationId(allItems, automaticNotificationId);
        assertThat(automatic.path("automatic").booleanValue()).isTrue();
        assertThat(automatic.path("readAt").isNull()).isTrue();
    }

    @Test
    @DisplayName("UT-BE-CORP-051 EXAM_REMINDER가 아닌 유형은 400이고 발송하지 않는다")
    void rejectsNonReminderNotificationType() {
        MvcTestResult result = send(Map.of("notificationType", "EXAM_REJECTED",
                "assignmentIds", List.of(employee1Assignment)), login(HR_EMAIL));

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(body(result).path("error").path("code").asString()).isEqualTo("VALIDATION_FAILED");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications "
                + "WHERE notification_type = 'EXAM_REMINDER'", Integer.class)).isZero();
    }

    @Test
    @DisplayName("UT-BE-CORP-052 이력은 본인 회사 알림만 반환하고 건강정보 본문은 포함하지 않는다")
    void historyIsCompanyScopedAndOmitsNotificationBody() {
        long otherCompanyAssignment = insertOtherCompanyAssignment();
        jdbc.update("INSERT INTO notifications (exam_assignment_id, created_by_account_id, notification_type, "
                + "title, body) VALUES (?, ?, 'EXAM_REMINDER', '검진 안내(가짜)', '건강 결과는 알림 본문(가짜)')",
                employee1Assignment, accountId(HR_EMAIL));
        long ownNotificationId = lastInsertId();
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status) "
                + "VALUES (?, 'SENT')", ownNotificationId);
        jdbc.update("INSERT INTO notifications (exam_assignment_id, created_by_account_id, notification_type, "
                + "title, body) VALUES (?, ?, 'EXAM_REMINDER', '검진 안내(가짜)', '다른 회사 알림 본문(가짜)')",
                otherCompanyAssignment, accountId(HR_EMAIL));
        long otherNotificationId = lastInsertId();
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status) "
                + "VALUES (?, 'SENT')", otherNotificationId);

        JsonNode items = body(get("/api/v1/exam-notifications/history", login(HR_EMAIL)))
                .path("data").path("items");

        assertThat(items.size()).isEqualTo(1);
        assertThat(items.path(0).path("notificationId").longValue()).isEqualTo(ownNotificationId);
        assertThat(items.path(0).path("employeeId").longValue()).isEqualTo(employee1Id);
        assertThat(items.path(0).path("body").isMissingNode()).isTrue();
        assertThat(items.toString()).doesNotContain("건강 결과", "다른 회사 알림 본문");
    }

    @Test
    @DisplayName("UT-BE-CORP-101 인사 담당자가 아니면 검진 독려 발송과 이력을 볼 수 없다")
    void restrictsReminderApiToCompanyAdmins() {
        assertThat(send(List.of(employee1Assignment), healthToken)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get("/api/v1/exam-notifications/history", login(EMPLOYEE1_EMAIL))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri("/api/v1/exam-notifications/history").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("UT-BE-CORP-102 결과지 반려 알림과 추가검진 알림은 이력에 나오지 않는다")
    void historyExcludesRejectedAndAdditionalExamNotifications() {
        jdbc.update("INSERT INTO notifications (exam_assignment_id, notification_type, title, body) "
                + "VALUES (?, 'EXAM_REJECTED', '결과지 반려', '결과지 반려 안내')", employee1Assignment);
        long rejectedNotificationId = lastInsertId();
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status) "
                + "VALUES (?, 'SENT')", rejectedNotificationId);

        jdbc.update("INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no, due_on) "
                + "VALUES (?, ?, 'ADDITIONAL', 1, ?)", employee1Id, year,
                java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).plusDays(14));
        long additionalAssignmentId = lastInsertId();
        jdbc.update("INSERT INTO notifications (exam_assignment_id, notification_type, title, body) "
                + "VALUES (?, 'EXAM_REMINDER', '추가검진 알림', '추가검진 안내')", additionalAssignmentId);
        long additionalNotificationId = lastInsertId();
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status) "
                + "VALUES (?, 'SENT')", additionalNotificationId);

        JsonNode items = body(get("/api/v1/exam-notifications/history", login(HR_EMAIL)))
                .path("data").path("items");

        assertThat(items.size()).isZero();
    }

    @Test
    @DisplayName("UT-BE-CORP-111 가장 최근 발송이 실패한 검진 독려만 다시 보낸다")
    void retriesLatestFailedReminder() {
        jdbc.update("INSERT INTO notifications (exam_assignment_id, created_by_account_id, notification_type, title, body) "
                + "VALUES (?, ?, 'EXAM_REMINDER', '검진 독려', '검진을 완료해 주세요')",
                employee1Assignment, accountId(HR_EMAIL));
        long notificationId = lastInsertId();
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status, failure_reason) "
                + "VALUES (?, 'FAILED', '이전 발송 실패')", notificationId);

        MvcTestResult result = mvc.post().uri("/api/v1/exam-notifications/" + notificationId + "/resend")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + login(HR_EMAIL))
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode response = body(result).path("data");
        assertThat(response.path("notificationId").longValue()).isEqualTo(notificationId);
        assertThat(response.path("deliveryStatus").asString()).isEqualTo("SENT");
        assertThat(response.path("attemptedAt").asString()).endsWith("Z");
        assertThat(response.path("failureReason").isNull()).isTrue();
        assertThat(response.size()).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notification_deliveries WHERE notification_id = ?",
                Integer.class, notificationId)).isEqualTo(2);
    }

    @Test
    @DisplayName("UT-BE-CORP-112 가장 최근 발송이 실패하지 않았으면 재발송하지 않는다")
    void rejectsRetryWhenLatestDeliveryIsNotFailed() {
        jdbc.update("INSERT INTO notifications (exam_assignment_id, created_by_account_id, notification_type, title, body) "
                + "VALUES (?, ?, 'EXAM_REMINDER', '검진 독려', '검진을 완료해 주세요')",
                employee1Assignment, accountId(HR_EMAIL));
        long notificationId = lastInsertId();
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status, failure_reason) "
                + "VALUES (?, 'FAILED', '이전 발송 실패')", notificationId);
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status) "
                + "VALUES (?, 'SENT')", notificationId);

        MvcTestResult result = mvc.post().uri("/api/v1/exam-notifications/" + notificationId + "/resend")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + login(HR_EMAIL))
                .exchange();

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notification_deliveries WHERE notification_id = ?",
                Integer.class, notificationId)).isEqualTo(2);
    }

    @Test
    @DisplayName("UT-BE-CORP-113 다른 회사 알림은 재발송 대상으로 찾을 수 없다")
    void cannotRetryOtherCompanyReminder() {
        long otherCompanyAssignment = insertOtherCompanyAssignment();
        jdbc.update("INSERT INTO notifications (exam_assignment_id, notification_type, title, body) "
                + "VALUES (?, 'EXAM_REMINDER', '검진 독려', '검진을 완료해 주세요')", otherCompanyAssignment);
        long notificationId = lastInsertId();
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status) "
                + "VALUES (?, 'FAILED')", notificationId);

        MvcTestResult result = mvc.post().uri("/api/v1/exam-notifications/" + notificationId + "/resend")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + login(HR_EMAIL))
                .exchange();

        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notification_deliveries WHERE notification_id = ?",
                Integer.class, notificationId)).isEqualTo(1);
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
