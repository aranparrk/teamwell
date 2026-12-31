package com.teamwell.backend.dashboard;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamwell.backend.followup.FollowUpTestBase;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 내 건강 대시보드(API-EMP-001) 테스트. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 */
class MyDashboardTest extends FollowUpTestBase {

    private static final String URI = "/api/v1/dashboards/me";
    private static final String DONE_AT = "2026-12-02 03:04:05";

    @Autowired
    private EntityManager entityManager;

    private String employeeToken;

    @BeforeEach
    void loginEmployee() {
        employeeToken = login(EMPLOYEE1_EMAIL);
    }

    @Test
    @DisplayName("UT-BE-EMP-040 올해 정기검진·사후관리·다음 상담·읽지 않은 알림을 한 번에 준다")
    void summarizesMyHealth() {
        long caseId = insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, "IN_PROGRESS");
        insertItem(caseId, 1, DONE_AT);
        insertItem(caseId, 2, DONE_AT);
        insertItem(caseId, 3, null);
        long consultationId = insertConsultation(caseId, 2, "");
        insertGuidance(caseId, null, 1, false);

        JsonNode data = dashboard(employeeToken);

        JsonNode exam = data.path("currentExam");
        assertThat(exam.path("assignmentId").asLong()).isEqualTo(employee1Assignment);
        assertThat(exam.path("attendanceStatus").asString()).isEqualTo("NOT_EXAMINED");
        assertThat(exam.path("dueOn").asString()).isEqualTo(year + "-12-31");
        assertFollowUp(data, 1, 3, 2);
        JsonNode consultation = data.path("nextConsultation");
        assertThat(consultation.path("id").asLong()).isEqualTo(consultationId);
        assertThat(consultation.path("scheduledAt").asString()).endsWith("Z");
        assertThat(consultation.path("location").asString()).isEqualTo("상담실(가짜)");
        assertThat(data.path("unreadNotificationCount").asLong()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-EMP-041 데이터가 전혀 없으면 객체는 null, 개수는 0으로 200을 준다")
    void returnsNullAndZeroWithoutData() {
        jdbc.update("DELETE FROM exam_assignments WHERE id = ?", employee1Assignment);

        JsonNode data = dashboard(employeeToken);

        assertThat(data.has("currentExam")).isTrue();
        assertThat(data.path("currentExam").isNull()).isTrue();
        assertFollowUp(data, 0, 0, 0);
        assertThat(data.has("nextConsultation")).isTrue();
        assertThat(data.path("nextConsultation").isNull()).isTrue();
        assertThat(data.path("unreadNotificationCount").asLong()).isZero();
        assertThat(data.path("unreadNotificationCount").isNumber()).isTrue();
    }

    @Test
    @DisplayName("UT-BE-EMP-042 올해 정기검진만 고르고 지난해 검진과 추가검진은 고르지 않는다")
    void picksOnlyThisYearsRegularExam() {
        insertAdditionalAssignment(employee1Id, 1, year + "-06-30", null);
        jdbc.update("UPDATE exam_assignments SET exam_year = exam_year - 1 WHERE id = ?", employee1Assignment);

        assertThat(dashboard(employeeToken).path("currentExam").isNull()).isTrue();
    }

    @Test
    @DisplayName("UT-BE-EMP-043 관리 중인 건과 그 실천 항목만 세고 안내 전·끝난 건은 빼며 항목이 없는 건도 센다")
    void countsOnlyActiveCases() {
        long active = insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, "IN_PROGRESS");
        insertItem(active, 1, DONE_AT);
        insertItem(active, 2, null);
        insertCaseOnAdditionalExam(1, "IN_PROGRESS");
        insertItem(insertCaseOnAdditionalExam(2, "PENDING"), 1, null);
        insertItem(insertCaseOnAdditionalExam(3, "COMPLETED"), 1, DONE_AT);
        insertItem(insertCaseOnAdditionalExam(4, "CANCELED"), 1, null);

        assertFollowUp(dashboard(employeeToken), 2, 2, 1);
    }

    @Test
    @DisplayName("UT-BE-EMP-044 다음 상담은 지난·완료·취소된 상담을 빼고 가장 가까운 것을 준다")
    void picksNearestOpenConsultation() {
        long caseId = insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, "IN_PROGRESS");
        insertConsultation(caseId, -1, "");
        insertConsultation(caseId, 1, ", completed_at = UTC_TIMESTAMP(), completed_by_account_id = " + healthAccountId);
        insertConsultation(caseId, 2, ", canceled_at = UTC_TIMESTAMP()");
        insertConsultation(caseId, 5, "");
        long nearest = insertConsultation(caseId, 3, "");

        assertThat(dashboard(employeeToken).path("nextConsultation").path("id").asLong()).isEqualTo(nearest);
    }

    @Test
    @DisplayName("UT-BE-EMP-045 발송에 성공하고 읽지 않은 알림만 세며 다시 보낸 알림도 한 건으로 센다")
    void countsOnlySentUnreadNotifications() {
        long caseId = insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, "IN_PROGRESS");
        long resent = insertGuidance(caseId, null, 2, false);
        insertDelivery(resent, "SENT");
        insertGuidance(caseId, null, 1, true);
        insertDelivery(insertGuidance(caseId, null, null, false), "FAILED");
        // 검진 건에 연결되는 알림(결과지 반려)도 본인 알림이다.
        jdbc.update("INSERT INTO notifications (exam_assignment_id, notification_type, title, body) "
                + "VALUES (?, 'EXAM_REJECTED', '반려(가짜)', '본문(가짜)')", employee1Assignment);
        insertDelivery(lastInsertId(), "SENT");

        assertThat(dashboard(employeeToken).path("unreadNotificationCount").asLong()).isEqualTo(2);
    }

    @Test
    @DisplayName("UT-BE-EMP-046 다른 사람의 자료는 섞이지 않고 보건 담당자도 본인 것을 본다")
    void showsOnlyMine() {
        long others = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "IN_PROGRESS");
        insertItem(others, 1, DONE_AT);
        insertConsultation(others, 1, "");
        insertGuidance(others, null, 1, false);

        JsonNode mine = dashboard(employeeToken);
        assertThat(mine.path("currentExam").path("assignmentId").asLong()).isEqualTo(employee1Assignment);
        assertFollowUp(mine, 0, 0, 0);
        assertThat(mine.path("nextConsultation").isNull()).isTrue();
        assertThat(mine.path("unreadNotificationCount").asLong()).isZero();

        assertThat(dashboard(healthToken).path("currentExam").path("assignmentId").asLong())
                .isEqualTo(healthAssignment);
        assertFollowUp(dashboard(healthToken), 0, 0, 0);
    }

    @Test
    @DisplayName("UT-BE-EMP-047 로그인하지 않으면 401, 소속이 없거나 끝난 계정은 403이다")
    void rejectsWithoutAffiliation() {
        assertError(mvc.get().uri(URI).exchange(), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertError(get(URI, login(OPERATOR_EMAIL)), HttpStatus.FORBIDDEN, "FORBIDDEN");

        // 앞 요청이 읽어 둔 직원 정보가 남아 있으면 바뀐 소속이 보이지 않으므로 비우고 다시 읽게 한다.
        endEmployee(employee1Id);
        entityManager.clear();
        assertError(get(URI, employeeToken), HttpStatus.FORBIDDEN, "FORBIDDEN");
    }

    /** 검진 건마다 취소되지 않은 사후관리는 하나뿐이라, 건을 더 만들 때는 추가검진 건에 붙인다. */
    private long insertCaseOnAdditionalExam(int roundNo, String status) {
        long assignment = insertAdditionalAssignment(employee1Id, roundNo, null, null);
        return insertApprovedCase(assignment, employee1Id, employee1AccountId, status);
    }

    private void insertItem(long caseId, int sortOrder, String completedAt) {
        jdbc.update("INSERT INTO follow_up_checklist_items (follow_up_case_id, sort_order, item_text, completed_at) "
                + "VALUES (?, ?, ?, ?)", caseId, sortOrder, "실천 항목 " + sortOrder + "(가짜)", completedAt);
    }

    /** 지금부터 days일 뒤의 상담. closing은 완료·취소로 바꿀 때 덧붙이는 SET 절이다. */
    private long insertConsultation(long caseId, int days, String closing) {
        jdbc.update("INSERT INTO follow_up_consultations SET follow_up_case_id = ?, "
                + "scheduled_at = UTC_TIMESTAMP() + INTERVAL ? DAY, location = '상담실(가짜)', "
                + "created_by_account_id = ?" + closing, caseId, days, healthAccountId);
        return lastInsertId();
    }

    private void insertDelivery(long notificationId, String status) {
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status) VALUES (?, ?)",
                notificationId, status);
    }

    private JsonNode dashboard(String token) {
        MvcTestResult result = get(URI, token);
        assertThat(result).hasStatus(HttpStatus.OK);
        return body(result).path("data");
    }

    private void assertFollowUp(JsonNode data, int activeCases, int total, int completed) {
        JsonNode followUp = data.path("followUp");
        assertThat(followUp.path("activeCaseCount").asInt()).isEqualTo(activeCases);
        assertThat(followUp.path("checklistTotal").asInt()).isEqualTo(total);
        assertThat(followUp.path("checklistCompleted").asInt()).isEqualTo(completed);
    }

    private void assertError(MvcTestResult result, HttpStatus expected, String code) {
        assertThat(result).hasStatus(expected);
        assertThat(body(result).path("error").path("code").asString()).isEqualTo(code);
    }
}
