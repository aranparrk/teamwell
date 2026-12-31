package com.teamwell.backend.followup;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 사후관리 후보 목록(API-HEALTH-006) 테스트. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 */
class FollowUpCandidateTest extends FollowUpTestBase {

    private JsonNode candidates(String query) {
        MvcTestResult result = get("/api/v1/follow-up-candidates?examYear=" + year + query);
        assertThat(result).hasStatus(HttpStatus.OK);
        return body(result).path("data");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-051 질환의심이 먼저 나오고 정상A·정상B만 있는 직원은 나오지 않는다")
    void suspectedFirstAndNormalExcluded() {
        insertApprovedSubmission(employee1Assignment, employee1AccountId, "2026-12-01 01:00:00", "UNDER_TREATMENT");
        insertApprovedSubmission(employee2Assignment, employee2AccountId, "2026-12-01 01:00:00", "NORMAL_A",
                "HYPERTENSION_DIABETES_DYSLIPIDEMIA_SUSPECTED");
        insertApprovedSubmission(regularAssignment(employeeId(HR_EMAIL)), accountId(HR_EMAIL),
                "2026-12-01 01:00:00", "NORMAL_B");

        JsonNode data = candidates("");

        assertThat(data.path("totalCount").longValue()).isEqualTo(2);
        assertThat(data.path("items").path(0).path("employeeNo").asString()).isEqualTo("TEST-0004");
        assertThat(data.path("items").path(0).path("judgments").size()).isEqualTo(2);
        assertThat(data.path("items").path(1).path("employeeNo").asString()).isEqualTo("TEST-0003");
        assertThat(data.path("items").path(1).path("department").asString()).isEqualTo("개발팀");
        assertThat(data.path("items").path(0).path("approvedAt").isTextual()).isTrue();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-052 다른 보건 담당자가 있으면 본인 결과지는 후보에 나오지 않는다")
    void ownRecordIsExcluded() {
        insertSecondHealthManager(companyId(), "second-health@teamwell.test");
        insertApprovedSubmission(healthAssignment, healthAccountId, "2026-12-01 01:00:00",
                "GENERAL_DISEASE_SUSPECTED");
        insertApprovedSubmission(employee1Assignment, employee1AccountId, "2026-12-01 01:00:00",
                "GENERAL_DISEASE_SUSPECTED");

        JsonNode data = candidates("");

        assertThat(data.path("totalCount").longValue()).isEqualTo(1);
        assertThat(data.path("items").path(0).path("employeeNo").asString()).isEqualTo("TEST-0003");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-053 이미 대상인 직원은 빠지고 지정이 취소된 직원은 다시 후보에 나온다")
    void alreadyTargetsAreExcludedButCanceledReturn() {
        insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, "PENDING");
        insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "CANCELED");

        JsonNode data = candidates("");

        assertThat(data.path("totalCount").longValue()).isEqualTo(1);
        assertThat(data.path("items").path(0).path("employeeNo").asString()).isEqualTo("TEST-0004");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-054 승인되지 않은 결과지와 최신이 아닌 결과지는 후보에 나오지 않는다")
    void notApprovedOrNotLatestAreExcluded() {
        // 직원1: 검수 대기
        long pending = insertSubmission(employee1Assignment, employee1AccountId, "2026-12-01 01:00:00",
                "SUCCEEDED", "2026-11-20");
        insertJudgment(pending, "GENERAL_DISEASE_SUSPECTED");
        // 직원2: 옛 결과지는 승인됐지만 더 최신 결과지가 검수 대기
        insertApprovedSubmission(employee2Assignment, employee2AccountId, "2026-12-01 01:00:00",
                "GENERAL_DISEASE_SUSPECTED");
        long newer = insertSubmission(employee2Assignment, employee2AccountId, "2026-12-10 01:00:00",
                "SUCCEEDED", "2026-11-20");
        insertJudgment(newer, "GENERAL_DISEASE_SUSPECTED");
        // 인사 담당자: 반려
        long hrAssignment = regularAssignment(employeeId(HR_EMAIL));
        long rejected = insertSubmission(hrAssignment, accountId(HR_EMAIL), "2026-12-01 01:00:00", "SUCCEEDED",
                "2026-11-20");
        insertJudgment(rejected, "GENERAL_DISEASE_SUSPECTED");
        insertReview(rejected, "REJECTED");

        assertThat(candidates("").path("totalCount").longValue()).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-055 정기검진 결과지만 후보로 보고 추가검진 결과지는 후보에 나오지 않는다")
    void onlyRegularExamsAreCandidates() {
        insertApprovedSubmission(employee1Assignment, employee1AccountId, "2026-12-01 01:00:00",
                "GENERAL_DISEASE_SUSPECTED");
        long additional = insertAdditionalAssignment(employee2Id, 1, "2027-01-18", null);
        insertApprovedSubmission(additional, employee2AccountId, "2026-12-20 01:00:00",
                "GENERAL_DISEASE_SUSPECTED");

        JsonNode data = candidates("");

        assertThat(data.path("totalCount").longValue()).isEqualTo(1);
        assertThat(data.path("items").path(0).path("employeeNo").asString()).isEqualTo("TEST-0003");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-056 다른 기업·퇴사한 직원은 나오지 않고 쪽 나누기는 totalCount와 totalPages를 맞게 준다")
    void hiddenEmployeesExcludedAndPaged() {
        insertApprovedSubmission(employee1Assignment, employee1AccountId, "2026-12-01 01:00:00",
                "GENERAL_DISEASE_SUSPECTED");
        insertApprovedSubmission(regularAssignment(employeeId(HR_EMAIL)), accountId(HR_EMAIL),
                "2026-12-01 01:00:00", "GENERAL_DISEASE_SUSPECTED");
        insertApprovedSubmission(employee2Assignment, employee2AccountId, "2026-12-01 01:00:00",
                "GENERAL_DISEASE_SUSPECTED");
        endEmployee(employee2Id);
        insertApprovedSubmission(insertOtherCompanyAssignment(), employee1AccountId, "2026-12-01 01:00:00",
                "GENERAL_DISEASE_SUSPECTED");

        JsonNode first = candidates("&size=1&page=0");
        JsonNode second = candidates("&size=1&page=1");

        assertThat(first.path("totalCount").longValue()).isEqualTo(2);
        assertThat(first.path("totalPages").intValue()).isEqualTo(2);
        assertThat(first.path("items").size()).isEqualTo(1);
        assertThat(second.path("items").size()).isEqualTo(1);
        assertThat(second.path("items").path(0).path("employeeNo").asString())
                .isNotEqualTo(first.path("items").path(0).path("employeeNo").asString());
    }

    @Test
    @DisplayName("UT-BE-HEALTH-057 후보 목록은 열람 기록을 남기지 않는다")
    void candidatesDoNotWriteAccessLog() {
        insertApprovedSubmission(employee1Assignment, employee1AccountId, "2026-12-01 01:00:00",
                "GENERAL_DISEASE_SUSPECTED");
        int before = totalAccessLogCount();

        candidates("");

        assertThat(totalAccessLogCount()).isEqualTo(before);
    }
}
