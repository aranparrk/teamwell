package com.teamwell.backend.followup;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 사후관리 대상 지정(API-HEALTH-007) 테스트. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 */
class FollowUpCaseCreateTest extends FollowUpTestBase {

    private static final String URI = "/api/v1/follow-up-cases";

    private MvcTestResult create(long submissionId) {
        return post(URI, """
                {"submissionId": %d, "designationReason": "공복혈당 질환의심 판정"}
                """.formatted(submissionId));
    }

    private int caseCount(long assignmentId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM follow_up_cases WHERE exam_assignment_id = ?",
                Integer.class, assignmentId);
    }

    private String errorCode(MvcTestResult result) {
        return body(result).path("error").path("code").asString();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-058 승인된 결과지를 지정하면 201과 안내 전 상태가 되고 담당자는 지정한 사람이다")
    void createsPendingCaseAssignedToDesignator() {
        long submission = insertApprovedSubmission(employee1Assignment, employee1AccountId,
                "2026-12-01 01:00:00", "GENERAL_DISEASE_SUSPECTED");

        MvcTestResult result = create(submission);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        JsonNode data = body(result).path("data");
        assertThat(data.path("status").asString()).isEqualTo("PENDING");
        assertThat(data.path("designatedAt").isTextual()).isTrue();
        var row = jdbc.queryForMap("SELECT * FROM follow_up_cases WHERE id = ?", data.path("caseId").longValue());
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(((Number) row.get("exam_submission_id")).longValue()).isEqualTo(submission);
        assertThat(((Number) row.get("employee_id")).longValue()).isEqualTo(employee1Id);
        assertThat(((Number) row.get("designated_by_account_id")).longValue()).isEqualTo(healthAccountId);
        assertThat(((Number) row.get("assigned_to_account_id")).longValue()).isEqualTo(healthAccountId);
        assertThat(row.get("designation_reason")).isEqualTo("공복혈당 질환의심 판정");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-059 지정이 취소된 검진 건은 다시 지정할 수 있다")
    void canceledCaseCanBeDesignatedAgain() {
        long submission = insertApprovedSubmission(employee1Assignment, employee1AccountId,
                "2026-12-01 01:00:00", "GENERAL_DISEASE_SUSPECTED");
        insertCase(employee1Assignment, submission, employee1Id, "CANCELED");

        assertThat(create(submission)).hasStatus(HttpStatus.CREATED);
        assertThat(caseCount(employee1Assignment)).isEqualTo(2);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-060 같은 검진 건을 두 번 지정하면 두 번째는 409 DUPLICATE_RESOURCE다")
    void duplicateDesignationIsConflict() {
        long submission = insertApprovedSubmission(employee1Assignment, employee1AccountId,
                "2026-12-01 01:00:00", "GENERAL_DISEASE_SUSPECTED");

        assertThat(create(submission)).hasStatus(HttpStatus.CREATED);
        MvcTestResult second = create(submission);

        assertThat(second).hasStatus(HttpStatus.CONFLICT);
        assertThat(errorCode(second)).isEqualTo("DUPLICATE_RESOURCE");
        assertThat(caseCount(employee1Assignment)).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-061 다른 보건 담당자가 있으면 본인 결과지 지정은 403 FORBIDDEN이다")
    void ownRecordIsForbidden() {
        insertSecondHealthManager(companyId(), "second-health@teamwell.test");
        long submission = insertApprovedSubmission(healthAssignment, healthAccountId, "2026-12-01 01:00:00",
                "GENERAL_DISEASE_SUSPECTED");

        MvcTestResult result = create(submission);

        assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(errorCode(result)).isEqualTo("FORBIDDEN");
        assertThat(caseCount(healthAssignment)).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-062 승인되지 않은 결과지와 최신이 아닌 결과지는 409 INVALID_STATE다")
    void notApprovedOrNotLatestIsInvalidState() {
        long pending = insertSubmission(employee1Assignment, employee1AccountId, "2026-12-01 01:00:00",
                "SUCCEEDED", "2026-11-20");
        long older = insertApprovedSubmission(employee2Assignment, employee2AccountId, "2026-12-01 01:00:00",
                "GENERAL_DISEASE_SUSPECTED");
        insertSubmission(employee2Assignment, employee2AccountId, "2026-12-10 01:00:00", "SUCCEEDED",
                "2026-11-20");
        long hrAssignment = regularAssignment(employeeId(HR_EMAIL));
        long rejected = insertSubmission(hrAssignment, accountId(HR_EMAIL), "2026-12-01 01:00:00", "SUCCEEDED",
                "2026-11-20");
        insertReview(rejected, "REJECTED");

        for (long submission : new long[] {pending, older, rejected}) {
            MvcTestResult result = create(submission);
            assertThat(result).as("submission " + submission).hasStatus(HttpStatus.CONFLICT);
            assertThat(errorCode(result)).isEqualTo("INVALID_STATE");
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM follow_up_cases", Integer.class)).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-063 추가검진 결과지를 지정하면 409 INVALID_STATE로 막는다")
    void additionalExamIsInvalidState() {
        long additional = insertAdditionalAssignment(employee1Id, 1, "2027-01-18", null);
        long submission = insertApprovedSubmission(additional, employee1AccountId, "2026-12-20 01:00:00",
                "GENERAL_DISEASE_SUSPECTED");

        MvcTestResult result = create(submission);

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        assertThat(errorCode(result)).isEqualTo("INVALID_STATE");
        assertThat(body(result).path("error").path("message").asString()).contains("정기검진");
        assertThat(caseCount(additional)).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-064 지정 사유가 없거나 공백이거나 500자를 넘거나 결과지 ID가 없으면 400 VALIDATION_FAILED다")
    void invalidInputIsRejected() {
        long submission = insertApprovedSubmission(employee1Assignment, employee1AccountId,
                "2026-12-01 01:00:00", "GENERAL_DISEASE_SUSPECTED");
        String tooLong = "가".repeat(501);

        for (String json : new String[] {
                "{\"submissionId\": %d}".formatted(submission),
                "{\"submissionId\": %d, \"designationReason\": \"   \"}".formatted(submission),
                "{\"submissionId\": %d, \"designationReason\": \"%s\"}".formatted(submission, tooLong),
                "{\"designationReason\": \"사유(가짜)\"}"}) {
            MvcTestResult result = post(URI, json);
            assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
            assertThat(errorCode(result)).isEqualTo("VALIDATION_FAILED");
        }
        // 500자는 허용한다.
        assertThat(post(URI, "{\"submissionId\": %d, \"designationReason\": \"%s\"}"
                .formatted(submission, "가".repeat(500)))).hasStatus(HttpStatus.CREATED);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-065 담당자는 같은 기업 보건 담당자만 고를 수 있고 그 밖의 계정은 400이다")
    void assigneeMustBeHealthManagerOfSameCompany() {
        long submission = insertApprovedSubmission(employee1Assignment, employee1AccountId,
                "2026-12-01 01:00:00", "GENERAL_DISEASE_SUSPECTED");
        long otherHealth = insertSecondHealthManager(companyId(), "health2@teamwell.test");
        String template = "{\"submissionId\": %d, \"designationReason\": \"사유(가짜)\", \"assignedToAccountId\": %d}";

        // 임직원 계정과 없는 계정은 담당자가 될 수 없다.
        for (long invalid : new long[] {employee2AccountId, 999_999_999L}) {
            MvcTestResult result = post(URI, template.formatted(submission, invalid));
            assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
            assertThat(errorCode(result)).isEqualTo("VALIDATION_FAILED");
        }
        assertThat(caseCount(employee1Assignment)).isZero();

        MvcTestResult ok = post(URI, template.formatted(submission, otherHealth));
        assertThat(ok).hasStatus(HttpStatus.CREATED);
        long caseId = body(ok).path("data").path("caseId").longValue();
        assertThat(jdbc.queryForObject("SELECT assigned_to_account_id FROM follow_up_cases WHERE id = ?",
                Long.class, caseId)).isEqualTo(otherHealth);
        assertThat(jdbc.queryForObject("SELECT designated_by_account_id FROM follow_up_cases WHERE id = ?",
                Long.class, caseId)).isEqualTo(healthAccountId);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-066 다른 기업·퇴사한 직원·없는 결과지는 404이고 사후관리 건을 만들지 않는다")
    void hiddenSubmissionsAreNotFound() {
        long otherSubmission = insertApprovedSubmission(insertOtherCompanyAssignment(), employee1AccountId,
                "2026-12-01 01:00:00", "GENERAL_DISEASE_SUSPECTED");
        long endedSubmission = insertApprovedSubmission(employee2Assignment, employee2AccountId,
                "2026-12-01 01:00:00", "GENERAL_DISEASE_SUSPECTED");
        endEmployee(employee2Id);

        for (long id : new long[] {otherSubmission, endedSubmission, 999_999_999L}) {
            MvcTestResult result = create(id);
            assertThat(result).as("submission " + id).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(errorCode(result)).isEqualTo("RESOURCE_NOT_FOUND");
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM follow_up_cases", Integer.class)).isZero();
    }
}
