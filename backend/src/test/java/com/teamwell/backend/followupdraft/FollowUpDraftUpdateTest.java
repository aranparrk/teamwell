package com.teamwell.backend.followupdraft;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 안내 초안 저장·검토 완료(API-HEALTH-014) 테스트. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 */
class FollowUpDraftUpdateTest extends DraftTestBase {

    private static final String ORIGINAL = "안녕하세요 {employeeName}님, 원본(가짜)";

    private MvcTestResult update(long draftId, String json) {
        return patch("/api/v1/follow-up-drafts/" + draftId, json);
    }

    private String column(long draftId, String column) {
        flush();
        return jdbc.queryForObject("SELECT " + column + " FROM follow_up_drafts WHERE id = ?", String.class, draftId);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-098 수정본을 저장하고 검토 완료하면 검토자·시각이 남고 AI 원본은 그대로다")
    void editAndCompleteReview() {
        long draftId = insertDraft(openCase("PENDING"), null, false);

        MvcTestResult result = update(draftId, "{\"editedBody\":\"수정한 안내문(가짜)\",\"reviewCompleted\":true}");

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = body(result).path("data");
        assertThat(data.path("draftId").longValue()).isEqualTo(draftId);
        assertThat(data.path("editedBody").asString()).isEqualTo("수정한 안내문(가짜)");
        assertThat(data.path("reviewedAt").asString()).endsWith("Z");
        assertThat(column(draftId, "edited_body")).isEqualTo("수정한 안내문(가짜)");
        assertThat(column(draftId, "generated_body")).isEqualTo(ORIGINAL);
        assertThat(column(draftId, "reviewed_at")).isNotNull();
        assertThat(jdbc.queryForObject("SELECT reviewed_by_account_id FROM follow_up_drafts WHERE id = ?", Long.class,
                draftId)).isEqualTo(healthAccountId);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-099 수정본만 임시 저장하면 검토 완료가 아니다")
    void draftSaveIsNotReview() {
        long draftId = insertDraft(openCase("PENDING"), null, false);

        MvcTestResult result = update(draftId, "{\"editedBody\":\"임시 저장(가짜)\"}");

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(body(result).path("data").path("reviewedAt").isNull()).isTrue();
        assertThat(column(draftId, "edited_body")).isEqualTo("임시 저장(가짜)");
        assertThat(column(draftId, "reviewed_at")).isNull();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-100 검토 완료 뒤 본문을 고치면 검토 완료가 풀리고 같은 글을 다시 저장하면 풀리지 않는다")
    void editingAfterReviewReleasesIt() {
        long draftId = insertDraft(openCase("PENDING"), "검토한 글(가짜)", true);

        MvcTestResult same = update(draftId, "{\"editedBody\":\"검토한 글(가짜)\"}");
        assertThat(same).hasStatus(HttpStatus.OK);
        assertThat(body(same).path("data").path("reviewedAt").isNull()).isFalse();

        MvcTestResult changed = update(draftId, "{\"editedBody\":\"고친 글(가짜)\"}");
        assertThat(changed).hasStatus(HttpStatus.OK);
        assertThat(body(changed).path("data").path("reviewedAt").isNull()).isTrue();
        assertThat(column(draftId, "reviewed_at")).isNull();
        assertThat(column(draftId, "reviewed_by_account_id")).isNull();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-101 reviewCompleted=false면 검토 완료만 풀리고 본문은 그대로다")
    void releaseReviewKeepsBody() {
        long draftId = insertDraft(openCase("PENDING"), "검토한 글(가짜)", true);

        MvcTestResult result = update(draftId, "{\"reviewCompleted\":false}");

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(body(result).path("data").path("reviewedAt").isNull()).isTrue();
        assertThat(column(draftId, "edited_body")).isEqualTo("검토한 글(가짜)");
        assertThat(column(draftId, "reviewed_at")).isNull();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-102 editedBody를 null로 보내면 수정본을 지워 AI 원본을 쓰고 검토 완료도 풀린다")
    void nullEditedBodyClearsEdit() {
        long draftId = insertDraft(openCase("PENDING"), "검토한 글(가짜)", true);

        MvcTestResult result = update(draftId, "{\"editedBody\":null}");

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(body(result).path("data").path("editedBody").isNull()).isTrue();
        assertThat(column(draftId, "edited_body")).isNull();
        assertThat(column(draftId, "reviewed_at")).isNull();
        assertThat(column(draftId, "generated_body")).isEqualTo(ORIGINAL);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-103 reviewCompleted만 보내면 본문은 건드리지 않는다")
    void reviewOnlyKeepsBody() {
        long draftId = insertDraft(openCase("PENDING"), "고친 글(가짜)", false);

        MvcTestResult result = update(draftId, "{\"reviewCompleted\":true}");

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(body(result).path("data").path("editedBody").asString()).isEqualTo("고친 글(가짜)");
        assertThat(body(result).path("data").path("reviewedAt").isNull()).isFalse();
        assertThat(column(draftId, "edited_body")).isEqualTo("고친 글(가짜)");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-104 두 칸 모두 없거나 빈 문자열이거나 2,000자를 넘으면 400 VALIDATION_FAILED이고 저장하지 않는다")
    void invalidRequestsAreRejected() {
        long draftId = insertDraft(openCase("PENDING"), null, false);

        Map<String, String> invalid = new LinkedHashMap<>();
        invalid.put("두 칸 모두 없음", "{}");
        invalid.put("빈 문자열", "{\"editedBody\":\"\"}");
        invalid.put("공백만", "{\"editedBody\":\"   \"}");
        invalid.put("2,001자", "{\"editedBody\":\"" + "가".repeat(2001) + "\"}");
        invalid.forEach((label, json) -> {
            MvcTestResult result = update(draftId, json);
            assertThat(result).as(label).hasStatus(HttpStatus.BAD_REQUEST);
            assertThat(errorCode(result)).as(label).isEqualTo("VALIDATION_FAILED");
        });
        assertThat(column(draftId, "edited_body")).isNull();

        // 정확히 2,000자는 저장된다.
        assertThat(update(draftId, "{\"editedBody\":\"" + "가".repeat(2000) + "\"}")).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-105 발송에 성공한 초안은 409 INVALID_STATE이고 발송 실패만 있는 초안은 고칠 수 있다")
    void sentDraftCannotBeEdited() {
        long caseId = openCase("IN_PROGRESS");
        long sent = insertDraft(caseId, null, true);
        long failedOnly = insertDraft(caseId, null, true);
        insertGuidance(caseId, sent, 1, false);
        insertFailedGuidance(caseId, failedOnly);

        MvcTestResult conflict = update(sent, "{\"editedBody\":\"고친 글(가짜)\"}");
        MvcTestResult allowed = update(failedOnly, "{\"editedBody\":\"고친 글(가짜)\"}");

        assertThat(conflict).hasStatus(HttpStatus.CONFLICT);
        assertThat(errorCode(conflict)).isEqualTo("INVALID_STATE");
        assertThat(column(sent, "edited_body")).isNull();
        assertThat(allowed).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-106 완료·취소된 건의 초안은 409 INVALID_STATE이다")
    void closedCaseDraftCannotBeEdited() {
        long completed = insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, "COMPLETED");
        long canceled = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "CANCELED");

        for (long caseId : new long[] {completed, canceled}) {
            long draftId = insertDraft(caseId, null, false);
            MvcTestResult result = update(draftId, "{\"editedBody\":\"고친 글(가짜)\"}");
            assertThat(result).hasStatus(HttpStatus.CONFLICT);
            assertThat(errorCode(result)).isEqualTo("INVALID_STATE");
            assertThat(column(draftId, "edited_body")).isNull();
        }
    }

    @Test
    @DisplayName("UT-BE-HEALTH-107 다른 기업·퇴사한 직원·없는 초안은 404이다")
    void hiddenDraftsAreNotFound() {
        HiddenCases hidden = insertHiddenCases();

        for (long id : hidden.draftIds()) {
            MvcTestResult result = update(id, "{\"editedBody\":\"고친 글(가짜)\"}");
            assertThat(result).as("draft " + id).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(errorCode(result)).isEqualTo("RESOURCE_NOT_FOUND");
        }
        assertThat(column(hidden.otherDraft(), "edited_body")).isNull();
    }
}
