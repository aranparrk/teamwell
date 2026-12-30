package com.teamwell.backend.dashboard;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneId;

import com.teamwell.backend.followup.FollowUpTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/** 기업 인사 담당자 대시보드(API-CORP-001)를 MySQL에서 확인한다. */
class CorpDashboardTest extends FollowUpTestBase {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private JsonNode dashboard() {
        return dashboard(null);
    }

    private JsonNode dashboard(Integer examYear) {
        String uri = examYear == null ? "/api/v1/dashboards/corp"
                : "/api/v1/dashboards/corp?examYear=" + examYear;
        MvcTestResult result = get(uri, login(HR_EMAIL));
        assertThat(result).hasStatus(HttpStatus.OK);
        return body(result).path("data");
    }

    @Test
    @DisplayName("UT-BE-CORP-048 인사 담당자가 아니면 대시보드 조회를 거부한다")
    void onlyCompanyAdminCanOpenDashboard() {
        assertThat(get("/api/v1/dashboards/corp", healthToken)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get("/api/v1/dashboards/corp", login(EMPLOYEE1_EMAIL))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri("/api/v1/dashboards/corp").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("UT-BE-CORP-045 선택한 연도의 정기검진 현황을 집계한다")
    void countsRegularAttendanceForActiveEmployees() {
        long hrAssignment = regularAssignment(employeeId(HR_EMAIL));
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'COMPLETED', completed_at = UTC_TIMESTAMP() "
                + "WHERE id = ?", employee1Assignment);
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'NOT_EXAMINED' WHERE id = ?", employee2Assignment);
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'PENDING_CONFIRMATION', reported_exam_on = ? "
                + "WHERE id = ?", LocalDate.now(SEOUL), healthAssignment);
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'EXCLUDED' WHERE id = ?", hrAssignment);
        insertAdditionalAssignment(employee1Id, 1, LocalDate.now(SEOUL).plusDays(2).toString(), null);
        endEmployee(employee2Id);

        JsonNode data = dashboard(year);

        assertThat(data.path("examYear").intValue()).isEqualTo(year);
        assertThat(data.path("totalEmployeeCount").longValue()).isEqualTo(4);
        assertThat(data.path("examTargetCount").longValue()).isEqualTo(2);
        assertThat(data.path("completedCount").longValue()).isEqualTo(1);
        assertThat(data.path("notExaminedCount").longValue()).isZero();
        assertThat(data.path("pendingConfirmationCount").longValue()).isEqualTo(1);
        assertThat(data.path("completionRate").doubleValue()).isEqualTo(50.0);
        assertThat(data.path("excludedCount").longValue()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-CORP-046 검진 대상자가 없으면 완료율을 null로 반환한다")
    void returnsNullCompletionRateWithoutTargets() {
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'EXCLUDED' "
                + "WHERE exam_year = ? AND exam_type = 'REGULAR' AND employee_id IN "
                + "(SELECT id FROM employees WHERE company_id = ?)", year, companyId());

        JsonNode data = dashboard();

        assertThat(data.path("examTargetCount").longValue()).isZero();
        assertThat(data.path("completionRate").isNull()).isTrue();
    }

    @Test
    @DisplayName("UT-BE-CORP-047 30일 이내 마감인 정기검진 미수검자만 마감 임박 목록에 포함한다")
    void listsOnlyUnexaminedAssignmentsDueWithinThirtyDays() {
        LocalDate today = LocalDate.now(SEOUL);
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'NOT_EXAMINED', due_on = ? WHERE id = ?",
                today.plusDays(30), employee1Assignment);
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'NOT_EXAMINED', due_on = ? WHERE id = ?",
                today.plusDays(31), employee2Assignment);
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'PENDING_CONFIRMATION', reported_exam_on = ?, "
                + "due_on = ? WHERE id = ?", today, today.plusDays(1), healthAssignment);
        long hrAssignment = regularAssignment(employeeId(HR_EMAIL));
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'NOT_EXAMINED', due_on = ? WHERE id = ?",
                today.minusDays(1), hrAssignment);

        JsonNode rows = dashboard().path("dueSoon");

        assertThat(rows.size()).isEqualTo(1);
        assertThat(rows.path(0).path("assignmentId").longValue()).isEqualTo(employee1Assignment);
        assertThat(rows.path(0).path("employeeId").longValue()).isEqualTo(employee1Id);
        assertThat(rows.path(0).path("department").asString()).isEqualTo("개발팀");
        assertThat(rows.path(0).path("dueOn").asString()).isEqualTo(today.plusDays(30).toString());
        assertThat(rows.path(0).path("daysLeft").longValue()).isEqualTo(30);
    }

    @Test
    @DisplayName("UT-BE-CORP-096 최근 알림은 최신 정기검진 발송 결과 5건을 반환한다")
    void listsLatestNotificationDeliveryResults() {
        long[] notificationIds = new long[6];
        for (int index = 0; index < notificationIds.length; index++) {
            jdbc.update("INSERT INTO notifications (exam_assignment_id, notification_type, title, body) "
                    + "VALUES (?, 'EXAM_REMINDER', ?, '알림 본문(가짜)')",
                    employee1Assignment, "테스트 알림 " + index);
            notificationIds[index] = lastInsertId();
            jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status, attempted_at) "
                    + "VALUES (?, 'FAILED', DATE_SUB(UTC_TIMESTAMP(), INTERVAL ? DAY))",
                    notificationIds[index], 10 - index);
        }
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status, attempted_at) "
                + "VALUES (?, 'SENT', UTC_TIMESTAMP())", notificationIds[5]);

        JsonNode rows = dashboard().path("recentNotifications");

        assertThat(rows.size()).isEqualTo(5);
        assertThat(rows.path(0).path("notificationId").longValue()).isEqualTo(notificationIds[5]);
        assertThat(rows.path(0).path("deliveryStatus").asString()).isEqualTo("SENT");
        assertThat(rows.path(0).path("sentAt").asString()).endsWith("Z");
        assertThat(rows.path(0).path("employeeName").asString()).isEqualTo("테스트직원일");
        assertThat(rows.path(0).path("readAt").isNull()).isTrue();
        assertThat(rows.path(4).path("notificationId").longValue()).isEqualTo(notificationIds[1]);
    }

    @Test
    @DisplayName("UT-BE-CORP-097 최근 알림에서 사후관리 안내를 제외한다")
    void excludesFollowUpGuidanceFromRecentNotifications() {
        long caseId = insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, "IN_PROGRESS");
        long guidanceId = insertGuidance(caseId, null, 0, false);
        jdbc.update("INSERT INTO notifications (exam_assignment_id, notification_type, title, body) "
                + "VALUES (?, 'EXAM_REMINDER', '정기검진 안내(가짜)', '본문(가짜)')", employee2Assignment);
        long reminderId = lastInsertId();
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status, attempted_at) "
                + "VALUES (?, 'SENT', UTC_TIMESTAMP() - INTERVAL 1 MINUTE)", reminderId);

        JsonNode rows = dashboard().path("recentNotifications");

        assertThat(rows.size()).isEqualTo(1);
        assertThat(rows.path(0).path("notificationId").longValue()).isEqualTo(reminderId);
        assertThat(rows.path(0).path("title").asString()).isEqualTo("정기검진 안내(가짜)");
    }
}
