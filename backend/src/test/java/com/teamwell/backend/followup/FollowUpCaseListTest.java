package com.teamwell.backend.followup;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 사후관리 대상 목록(API-HEALTH-008) 테스트. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 */
class FollowUpCaseListTest extends FollowUpTestBase {

    private long hrId;
    private long hrAccountId;
    private long hrAssignment;

    private JsonNode list(String query) {
        MvcTestResult result = get("/api/v1/follow-up-cases?examYear=" + year + query);
        assertThat(result).hasStatus(HttpStatus.OK);
        return body(result).path("data");
    }

    private void prepareThreeCases() {
        hrId = employeeId(HR_EMAIL);
        hrAccountId = accountId(HR_EMAIL);
        hrAssignment = regularAssignment(hrId);
        insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, "IN_PROGRESS",
                "UNDER_TREATMENT");
        insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "PENDING",
                "GENERAL_DISEASE_SUSPECTED");
        insertApprovedCase(hrAssignment, hrId, hrAccountId, "CANCELED", "GENERAL_DISEASE_SUSPECTED");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-067 기본 조회는 취소를 빼고 질환의심을 먼저 주며 상태별 건수를 함께 준다")
    void defaultListExcludesCanceledAndSortsSuspectedFirst() {
        prepareThreeCases();

        JsonNode data = list("");

        assertThat(data.path("totalCount").longValue()).isEqualTo(2);
        assertThat(data.path("items").path(0).path("employeeNo").asString()).isEqualTo("TEST-0004");
        assertThat(data.path("items").path(0).path("status").asString()).isEqualTo("PENDING");
        assertThat(data.path("items").path(1).path("employeeNo").asString()).isEqualTo("TEST-0003");
        assertThat(data.path("items").path(1).path("judgments").path(0).asString()).isEqualTo("UNDER_TREATMENT");
        assertThat(data.path("counts").path("pending").longValue()).isEqualTo(1);
        assertThat(data.path("counts").path("inProgress").longValue()).isEqualTo(1);
        assertThat(data.path("counts").path("completed").longValue()).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-068 status=CANCELED이면 취소된 건만 주고 상태별 건수는 그대로다")
    void canceledFilterShowsOnlyCanceled() {
        prepareThreeCases();

        JsonNode data = list("&status=CANCELED");

        assertThat(data.path("totalCount").longValue()).isEqualTo(1);
        assertThat(data.path("items").path(0).path("employeeNo").asString()).isEqualTo("TEST-0001");
        assertThat(data.path("items").path(0).path("status").asString()).isEqualTo("CANCELED");
        assertThat(data.path("counts").path("pending").longValue()).isEqualTo(1);
        assertThat(data.path("counts").path("inProgress").longValue()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-069 판정·이름 또는 사번으로 거르고 쪽 나누기 값을 맞게 준다")
    void filtersAndPaging() {
        prepareThreeCases();

        assertThat(list("&judgment=UNDER_TREATMENT").path("items").path(0).path("employeeNo").asString())
                .isEqualTo("TEST-0003");
        assertThat(list("&keyword=직원이").path("totalCount").longValue()).isEqualTo(1);
        assertThat(list("&keyword=test-0003").path("items").path(0).path("employeeNo").asString())
                .isEqualTo("TEST-0003");
        assertThat(list("&keyword=없는사람").path("items").size()).isZero();

        JsonNode second = list("&size=1&page=1");
        assertThat(second.path("totalCount").longValue()).isEqualTo(2);
        assertThat(second.path("totalPages").intValue()).isEqualTo(2);
        assertThat(second.path("items").size()).isEqualTo(1);
        assertThat(second.path("items").path(0).path("employeeNo").asString()).isEqualTo("TEST-0003");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-070 퇴사한 직원의 건은 목록과 상태별 건수에서 빠진다")
    void resignedEmployeesAreHidden() {
        prepareThreeCases();
        endEmployee(employee2Id);

        JsonNode data = list("");

        assertThat(data.path("totalCount").longValue()).isEqualTo(1);
        assertThat(data.path("items").path(0).path("employeeNo").asString()).isEqualTo("TEST-0003");
        assertThat(data.path("counts").path("pending").longValue()).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-071 마지막 안내 발송 시각과 가장 최근 추가검진의 기한·결과지 상태를 함께 준다")
    void showsLastSentAndAdditionalExam() {
        long first = insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, "IN_PROGRESS");
        insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "PENDING");
        insertGuidance(first, null, 2, false);
        insertAdditionalAssignment(employee1Id, 1, "2026-12-30", first);
        long secondRound = insertAdditionalAssignment(employee1Id, 2, "2027-01-18", first);
        long submitted = insertSubmission(secondRound, employee1AccountId, "2026-12-20 01:00:00", "SUCCEEDED",
                "2026-12-19");
        insertJudgment(submitted, "GENERAL_DISEASE_SUSPECTED");

        JsonNode items = list("").path("items");
        JsonNode withGuidance = items.path(0).path("employeeNo").asString().equals("TEST-0003")
                ? items.path(0) : items.path(1);
        JsonNode withoutGuidance = withGuidance == items.path(0) ? items.path(1) : items.path(0);

        assertThat(withGuidance.path("lastSentAt").isTextual()).isTrue();
        assertThat(withGuidance.path("additionalExamDueOn").asString()).isEqualTo("2027-01-18");   // 2차(최근)
        assertThat(withGuidance.path("additionalExamReviewStatus").asString()).isEqualTo("PENDING_REVIEW");
        assertThat(withoutGuidance.path("lastSentAt").isNull()).isTrue();
        assertThat(withoutGuidance.path("additionalExamDueOn").isNull()).isTrue();
        assertThat(withoutGuidance.path("additionalExamReviewStatus").isNull()).isTrue();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-072 대상 목록은 열람 기록을 남기지 않는다")
    void listDoesNotWriteAccessLog() {
        prepareThreeCases();
        int before = totalAccessLogCount();

        list("");

        assertThat(totalAccessLogCount()).isEqualTo(before);
    }
}
