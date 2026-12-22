package com.teamwell.backend.dashboard;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamwell.backend.followup.FollowUpTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 보건관리 대시보드(API-HEALTH-005) 테스트. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 */
class HealthDashboardTest extends FollowUpTestBase {

    private JsonNode dashboard() {
        MvcTestResult result = get("/api/v1/dashboards/health?examYear=" + year);
        assertThat(result).hasStatus(HttpStatus.OK);
        return body(result).path("data");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-042 보건 담당자가 아니면 403이고 로그인하지 않으면 401이다")
    void onlyHealthManagerCanOpenDashboard() {
        assertThat(get("/api/v1/dashboards/health", login(EMPLOYEE1_EMAIL))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get("/api/v1/dashboards/health", login(HR_EMAIL))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri("/api/v1/dashboards/health").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-043 정기검진 대상·미제출·검수 대기·추출 확인 필요를 명세 기준으로 센다")
    void countsAssignmentsAndReviewWork() {
        // 직원1: 정상 추출, 검수 대기. 직원2: 검진일을 못 읽어 검수 대기이면서 추출 확인 필요.
        long first = insertSubmission(employee1Assignment, employee1AccountId, "2026-12-01 01:00:00",
                "SUCCEEDED", "2026-11-20");
        insertJudgment(first, "NORMAL_A");
        long second = insertSubmission(employee2Assignment, employee2AccountId, "2026-12-01 02:00:00",
                "SUCCEEDED", null);
        insertJudgment(second, "NORMAL_A");

        JsonNode data = dashboard();

        assertThat(data.path("assignmentCount").longValue()).isEqualTo(4);   // 시드: 인사·보건·직원 2명
        assertThat(data.path("notSubmittedCount").longValue()).isEqualTo(2);
        assertThat(data.path("pendingReviewCount").longValue()).isEqualTo(2);
        assertThat(data.path("needsCheckCount").longValue()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-044 사후관리가 0건이면 completionRate는 null이고 건수는 모두 0이다")
    void completionRateIsNullWithoutFollowUps() {
        JsonNode data = dashboard();

        assertThat(data.path("completionRate").isNull()).isTrue();
        assertThat(data.path("followUp").path("pending").longValue()).isZero();
        assertThat(data.path("followUp").path("inProgress").longValue()).isZero();
        assertThat(data.path("followUp").path("completed").longValue()).isZero();
        assertThat(data.path("recentGuidances").size()).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-045 관리 완료율은 취소를 뺀 전체 대비 완료 건수이고 취소 건은 세지 않는다")
    void completionRateExcludesCanceled() {
        insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, "COMPLETED");
        insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "IN_PROGRESS");
        insertApprovedCase(regularAssignment(employeeId(HR_EMAIL)), employeeId(HR_EMAIL), accountId(HR_EMAIL),
                "CANCELED");

        JsonNode data = dashboard();

        assertThat(data.path("followUp").path("pending").longValue()).isZero();
        assertThat(data.path("followUp").path("inProgress").longValue()).isEqualTo(1);
        assertThat(data.path("followUp").path("completed").longValue()).isEqualTo(1);
        assertThat(data.path("completionRate").doubleValue()).isEqualTo(0.5);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-046 퇴사한 직원은 대상 수·검수 대기·사후관리 숫자에서 모두 빠진다")
    void resignedEmployeesAreExcluded() {
        long submission = insertSubmission(employee2Assignment, employee2AccountId, "2026-12-01 02:00:00",
                "SUCCEEDED", "2026-11-20");
        insertJudgment(submission, "GENERAL_DISEASE_SUSPECTED");
        insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, "IN_PROGRESS");
        insertApprovedCase(regularAssignment(employeeId(HR_EMAIL)), employeeId(HR_EMAIL), accountId(HR_EMAIL),
                "PENDING");
        endEmployee(employee2Id);
        endEmployee(employeeId(HR_EMAIL));

        JsonNode data = dashboard();

        assertThat(data.path("assignmentCount").longValue()).isEqualTo(2);   // 보건, 직원1만 남는다
        assertThat(data.path("pendingReviewCount").longValue()).isZero();
        assertThat(data.path("followUp").path("pending").longValue()).isZero();
        assertThat(data.path("followUp").path("inProgress").longValue()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-047 안내를 처음 보낸 지 7일이 지났는데 열지 않은 건만 센다")
    void countsUnreadGuidancesOlderThanSevenDays() {
        long hrId = employeeId(HR_EMAIL);
        long old = insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, "IN_PROGRESS");
        long recent = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "IN_PROGRESS");
        long read = insertApprovedCase(regularAssignment(hrId), hrId, accountId(HR_EMAIL), "IN_PROGRESS");
        insertGuidance(old, null, 8, false);      // 8일 전 발송, 미열람 → 센다
        insertGuidance(recent, null, 3, false);   // 3일 전 발송 → 아직 아니다
        insertGuidance(read, null, 8, true);      // 8일 전 발송이지만 열었다 → 세지 않는다

        assertThat(dashboard().path("unreadOver7DaysCount").longValue()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-048 발송에 한 번도 성공하지 않은 초안만 세고 관리 완료 건의 초안은 세지 않는다")
    void countsDraftsNeverSent() {
        long unsentCase = insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, "IN_PROGRESS");
        insertDraft(unsentCase);                                         // 미발송 → 센다
        long sentCase = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "IN_PROGRESS");
        insertGuidance(sentCase, insertDraft(sentCase), 1, false);       // 발송 성공 → 세지 않는다
        long hrId = employeeId(HR_EMAIL);
        long completedCase = insertApprovedCase(regularAssignment(hrId), hrId, accountId(HR_EMAIL), "COMPLETED");
        insertDraft(completedCase);                                      // 관리 완료 건 → 세지 않는다

        assertThat(dashboard().path("unsentDraftCount").longValue()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-049 최근 발송 안내는 최근 순으로 5건까지만 준다")
    void recentGuidancesAreLatestFive() {
        long caseId = insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, "IN_PROGRESS");
        long[] ids = new long[6];
        for (int days = 1; days <= 6; days++) {
            ids[days - 1] = insertGuidance(caseId, null, days, false);   // ids[0]이 가장 최근(1일 전)
        }

        JsonNode recent = dashboard().path("recentGuidances");

        assertThat(recent.size()).isEqualTo(5);
        assertThat(recent.path(0).path("notificationId").longValue()).isEqualTo(ids[0]);
        assertThat(recent.path(4).path("notificationId").longValue()).isEqualTo(ids[4]);
        assertThat(recent.path(0).path("employeeName").asString()).isEqualTo("테스트직원일");
        assertThat(recent.path(0).path("readAt").isNull()).isTrue();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-050 다른 기업의 검진 대상과 사후관리는 숫자에 들어가지 않는다")
    void otherCompanyIsNotCounted() {
        long otherAssignment = insertOtherCompanyAssignment();
        long otherEmployee = jdbc.queryForObject("SELECT employee_id FROM exam_assignments WHERE id = ?",
                Long.class, otherAssignment);
        insertApprovedCase(otherAssignment, otherEmployee, employee1AccountId, "IN_PROGRESS");

        JsonNode data = dashboard();

        assertThat(data.path("assignmentCount").longValue()).isEqualTo(4);
        assertThat(data.path("followUp").path("inProgress").longValue()).isZero();
        assertThat(data.path("completionRate").isNull()).isTrue();
    }
}
