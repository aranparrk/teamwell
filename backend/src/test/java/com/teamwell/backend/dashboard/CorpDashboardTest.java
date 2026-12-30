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
        MvcTestResult result = get("/api/v1/dashboards/corp", login(HR_EMAIL));
        assertThat(result).hasStatus(HttpStatus.OK);
        return body(result).path("data");
    }

    @Test
    @DisplayName("인사 담당자가 아니면 대시보드 조회를 거부한다")
    void onlyCompanyAdminCanOpenDashboard() {
        assertThat(get("/api/v1/dashboards/corp", healthToken)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get("/api/v1/dashboards/corp", login(EMPLOYEE1_EMAIL))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri("/api/v1/dashboards/corp").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("올해 정기검진 현황은 제외·추가검진·퇴사자를 빼고 집계한다")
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

        JsonNode data = dashboard();

        assertThat(data.path("assignmentCount").longValue()).isEqualTo(2);
        assertThat(data.path("completedCount").longValue()).isEqualTo(1);
        assertThat(data.path("notExaminedCount").longValue()).isZero();
        assertThat(data.path("pendingConfirmationCount").longValue()).isEqualTo(1);
        assertThat(data.path("completionRate").doubleValue()).isEqualTo(0.5);
    }

    @Test
    @DisplayName("올해 정기검진 대상자가 없으면 완료율을 null로 반환한다")
    void returnsNullCompletionRateWithoutTargets() {
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'EXCLUDED' "
                + "WHERE exam_year = ? AND exam_type = 'REGULAR' AND employee_id IN "
                + "(SELECT id FROM employees WHERE company_id = ?)", year, companyId());

        JsonNode data = dashboard();

        assertThat(data.path("assignmentCount").longValue()).isZero();
        assertThat(data.path("completionRate").isNull()).isTrue();
    }

    @Test
    @DisplayName("30일 이내 마감인 정기검진 미수검자만 마감 임박 목록에 포함한다")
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

        JsonNode rows = dashboard().path("dueSoonNotExamined");

        assertThat(rows.size()).isEqualTo(1);
        assertThat(rows.path(0).path("assignmentId").longValue()).isEqualTo(employee1Assignment);
        assertThat(rows.path(0).path("dueOn").asString()).isEqualTo(today.plusDays(30).toString());
    }

    @Test
    @DisplayName("최근 알림은 회사의 올해 정기검진 발송 결과를 최신 시도 기준으로 5건 반환한다")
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
        assertThat(rows.path(0).path("attemptedAt").asString()).endsWith("Z");
        assertThat(rows.path(4).path("notificationId").longValue()).isEqualTo(notificationIds[1]);
    }
}
