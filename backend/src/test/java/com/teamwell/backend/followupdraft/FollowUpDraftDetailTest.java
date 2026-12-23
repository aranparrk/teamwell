package com.teamwell.backend.followupdraft;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 안내 초안 상세(API-HEALTH-013) 테스트. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 */
class FollowUpDraftDetailTest extends DraftTestBase {

    @Test
    @DisplayName("UT-BE-HEALTH-095 상세는 판정·소견·AI 요약·원본·수정본·참고 근거·검토자·발송 여부를 주고 VIEW_RESULT 기록을 남긴다")
    void detailReturnsEverythingAndWritesAccessLog() {
        long submission = insertApprovedSubmission(employee1Assignment, employee1AccountId,
                "2026-12-01 01:00:00", "GENERAL_DISEASE_SUSPECTED");
        long caseId = insertCase(employee1Assignment, submission, employee1Id, "PENDING");
        long draftId = insertDraft(caseId, "수정한 안내문(가짜)", true);
        insertGuidance(caseId, draftId, 1, false);

        MvcTestResult result = get("/api/v1/follow-up-drafts/" + draftId);

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = body(result).path("data");
        assertThat(data.path("draftId").longValue()).isEqualTo(draftId);
        assertThat(data.path("caseId").longValue()).isEqualTo(caseId);
        assertThat(data.path("employeeName").asString()).isEqualTo("테스트직원일");
        assertThat(data.path("caseStatus").asString()).isEqualTo("PENDING");
        assertThat(data.path("judgments").path(0).asString()).isEqualTo("GENERAL_DISEASE_SUSPECTED");
        assertThat(data.path("overallFinding").asString()).isEqualTo("예시 소견");
        assertThat(data.path("aiSummary").asString()).isEqualTo("요약(가짜)");
        assertThat(data.path("generatedBody").asString()).contains("{employeeName}").contains("원본(가짜)");
        assertThat(data.path("editedBody").asString()).isEqualTo("수정한 안내문(가짜)");
        assertThat(data.path("sourceReferences").path(0).path("title").asString()).isEqualTo("가짜 지침");
        assertThat(data.path("reviewedAt").asString()).endsWith("Z");
        assertThat(data.path("reviewedByName").asString()).isEqualTo("테스트보건");
        assertThat(data.path("sent").asBoolean()).isTrue();

        // 열람 기록: 근거 결과지, 대상 직원, 열람한 계정
        var log = jdbc.queryForMap("SELECT * FROM health_data_access_logs WHERE exam_submission_id = ?", submission);
        assertThat(log.get("access_type")).isEqualTo("VIEW_RESULT");
        assertThat(((Number) log.get("subject_employee_id")).longValue()).isEqualTo(employee1Id);
        assertThat(((Number) log.get("actor_account_id")).longValue()).isEqualTo(healthAccountId);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-096 다른 기업·퇴사한 직원·없는 초안은 404이고 열람 기록도 남기지 않는다")
    void hiddenDraftsAreNotFound() {
        HiddenCases hidden = insertHiddenCases();
        int before = totalAccessLogCount();

        for (long id : hidden.draftIds()) {
            MvcTestResult result = get("/api/v1/follow-up-drafts/" + id);
            assertThat(result).as("draft " + id).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(errorCode(result)).isEqualTo("RESOURCE_NOT_FOUND");
        }
        assertThat(totalAccessLogCount()).isEqualTo(before);
    }
}
