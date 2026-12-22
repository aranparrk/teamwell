package com.teamwell.backend.followup;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 사후관리 대상 상세(API-HEALTH-009) 테스트. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 */
class FollowUpCaseDetailTest extends FollowUpTestBase {

    @Test
    @DisplayName("UT-BE-HEALTH-073 상세는 판정·검사 항목·초안·안내·추가검진·상담·체크리스트를 주고 근거 결과지의 VIEW_RESULT 기록을 남긴다")
    void detailReturnsEverythingAndWritesAccessLog() {
        long submission = insertApprovedSubmission(employee1Assignment, employee1AccountId,
                "2026-12-01 01:00:00", "GENERAL_DISEASE_SUSPECTED");
        insertResultItem(submission);
        long caseId = insertCase(employee1Assignment, submission, employee1Id, "IN_PROGRESS");
        long draft = insertDraft(caseId);
        long notification = insertGuidance(caseId, draft, 2, false);
        long additional = insertAdditionalAssignment(employee1Id, 1, "2027-01-18", caseId);
        jdbc.update("INSERT INTO follow_up_consultations (follow_up_case_id, scheduled_at, location, "
                + "created_by_account_id) VALUES (?, '2026-12-24 05:00:00', '보건실(가짜)', ?)", caseId, healthAccountId);
        jdbc.update("INSERT INTO follow_up_checklist_items (follow_up_case_id, sort_order, item_text) "
                + "VALUES (?, 1, '병원 예약하기')", caseId);

        MvcTestResult result = get("/api/v1/follow-up-cases/" + caseId);

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = body(result).path("data");
        assertThat(data.path("caseId").longValue()).isEqualTo(caseId);
        assertThat(data.path("submissionId").longValue()).isEqualTo(submission);
        assertThat(data.path("status").asString()).isEqualTo("IN_PROGRESS");
        assertThat(data.path("designationReason").asString()).isEqualTo("지정 사유(가짜)");
        assertThat(data.path("designatedByName").asString()).isEqualTo("테스트보건");
        assertThat(data.path("assignedToName").asString()).isEqualTo("테스트보건");
        assertThat(data.path("employee").path("name").asString()).isEqualTo("테스트직원일");
        assertThat(data.path("judgments").path(0).asString()).isEqualTo("GENERAL_DISEASE_SUSPECTED");
        assertThat(data.path("items").path(0).path("itemName").asString()).isEqualTo("공복혈당");
        assertThat(data.path("overallFinding").asString()).isEqualTo("예시 소견");
        assertThat(data.path("drafts").path(0).path("draftId").longValue()).isEqualTo(draft);
        assertThat(data.path("drafts").path(0).path("sent").asBoolean()).isTrue();
        assertThat(data.path("guidances").path(0).path("notificationId").longValue()).isEqualTo(notification);
        assertThat(data.path("guidances").path(0).path("deliveryStatus").asString()).isEqualTo("SENT");
        assertThat(data.path("guidances").path(0).path("readAt").isNull()).isTrue();
        assertThat(data.path("additionalExams").path(0).path("assignmentId").longValue()).isEqualTo(additional);
        assertThat(data.path("additionalExams").path(0).path("dueOn").asString()).isEqualTo("2027-01-18");
        assertThat(data.path("additionalExams").path(0).path("reviewStatus").isNull()).isTrue();
        assertThat(data.path("consultations").path(0).path("location").asString()).isEqualTo("보건실(가짜)");
        assertThat(data.path("checklistItems").path(0).path("itemText").asString()).isEqualTo("병원 예약하기");
        assertThat(data.path("ownRecord").asBoolean()).isFalse();

        // 열람 기록: 근거 결과지, 대상 직원, 열람한 계정
        var log = jdbc.queryForMap("SELECT * FROM health_data_access_logs WHERE exam_submission_id = ?",
                submission);
        assertThat(log.get("access_type")).isEqualTo("VIEW_RESULT");
        assertThat(((Number) log.get("subject_employee_id")).longValue()).isEqualTo(employee1Id);
        assertThat(((Number) log.get("actor_account_id")).longValue()).isEqualTo(healthAccountId);
        get("/api/v1/follow-up-cases/" + caseId);   // 열 때마다 기록한다.
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM health_data_access_logs WHERE exam_submission_id = ?",
                Integer.class, submission)).isEqualTo(2);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-074 다른 기업·퇴사한 직원·없는 건은 404이고 열람 기록도 남기지 않는다")
    void hiddenCasesAreNotFound() {
        long otherAssignment = insertOtherCompanyAssignment();
        long otherEmployee = jdbc.queryForObject("SELECT employee_id FROM exam_assignments WHERE id = ?",
                Long.class, otherAssignment);
        long otherCase = insertApprovedCase(otherAssignment, otherEmployee, employee1AccountId, "IN_PROGRESS");
        long endedCase = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "COMPLETED");
        endEmployee(employee2Id);
        int before = totalAccessLogCount();

        for (long id : new long[] {otherCase, endedCase, 999_999_999L}) {
            MvcTestResult result = get("/api/v1/follow-up-cases/" + id);
            assertThat(result).as("case " + id).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(body(result).path("error").path("code").asString()).isEqualTo("RESOURCE_NOT_FOUND");
        }
        assertThat(totalAccessLogCount()).isEqualTo(before);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-075 보건 담당자 본인의 건은 ownRecord가 true다")
    void ownRecordIsMarked() {
        long caseId = insertApprovedCase(healthAssignment, healthEmployeeId, healthAccountId, "IN_PROGRESS");

        MvcTestResult result = get("/api/v1/follow-up-cases/" + caseId);

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(body(result).path("data").path("ownRecord").asBoolean()).isTrue();
    }
}
