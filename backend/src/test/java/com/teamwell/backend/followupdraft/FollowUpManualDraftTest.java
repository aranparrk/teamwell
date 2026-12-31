package com.teamwell.backend.followupdraft;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.teamwell.backend.examsubmission.JudgmentCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 직접 작성 안내문 만들기 테스트. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 */
class FollowUpManualDraftTest extends DraftTestBase {

    private MvcTestResult createManual(long caseId) {
        return post("/api/v1/follow-up-cases/" + caseId + "/manual-drafts", "");
    }

    private long draftId(MvcTestResult result) {
        return body(result).path("data").path("draftId").longValue();
    }

    private JsonNode data(String uri) {
        MvcTestResult result = get(uri);
        assertThat(result).hasStatus(HttpStatus.OK);
        return body(result).path("data");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-247 직접 작성하면 AI를 부르지 않고 기본 문장을 저장하며 목록·상세에 MANUAL로 나온다")
    void createsManualDraftWithoutAi() {
        long caseId = openCase("PENDING");

        MvcTestResult result = createManual(caseId);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        long draftId = draftId(result);
        assertThat(fakeAi.calls).isZero();
        var row = jdbc.queryForMap("SELECT * FROM follow_up_drafts WHERE id = ?", draftId);
        assertThat(row.get("draft_source")).isEqualTo("MANUAL");
        assertThat(row.get("ai_summary")).isNull();
        assertThat(row.get("reviewed_at")).isNull();
        assertThat(row.get("generated_body").toString()).contains("{employeeName}", "일반 질환의심", "확진검사");

        assertThat(data("/api/v1/follow-up-drafts/" + draftId).path("source").asString()).isEqualTo("MANUAL");
        assertThat(data("/api/v1/follow-up-drafts?caseId=" + caseId).path("items").get(0).path("source").asString())
                .isEqualTo("MANUAL");
        assertThat(data("/api/v1/follow-up-cases/" + caseId).path("drafts").get(0).path("source").asString())
                .isEqualTo("MANUAL");

        // AI로 만든 초안은 AI로 남는다.
        long aiDraftId = draftId(post("/api/v1/follow-up-cases/" + caseId + "/drafts", ""));
        assertThat(data("/api/v1/follow-up-drafts/" + aiDraftId).path("source").asString()).isEqualTo("AI");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-248 판정 조합에 맞는 다음 할 일을 넣고 유질환자에게는 확진검사를 말하지 않는다")
    void bodyFollowsJudgments() {
        String both = GuidanceBodyAssembler.assemble(
                List.of(JudgmentCode.UNDER_TREATMENT, JudgmentCode.GENERAL_DISEASE_SUSPECTED));
        String suspected = GuidanceBodyAssembler.assemble(List.of(JudgmentCode.GENERAL_DISEASE_SUSPECTED));
        String treatment = GuidanceBodyAssembler.assemble(List.of(JudgmentCode.UNDER_TREATMENT));
        String normal = GuidanceBodyAssembler.assemble(List.of(JudgmentCode.NORMAL_B));

        assertThat(both).contains("일반 질환의심, 유질환자", "다음 진료 때").doesNotContain("확진검사");
        assertThat(suspected).contains("\"일반 질환의심\"이에요.", "확진검사를 받아 주세요");
        assertThat(treatment).contains("\"유질환자\"예요.", "꾸준히 이어").doesNotContain("확진검사");
        assertThat(normal).contains("보건 담당자와 상담").doesNotContain("확진검사");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-249 안 보낸 직접 작성 안내문이 있으면 200으로 그것을 주고, 보낸 뒤에는 새로 만든다")
    void reusesUnsentManualDraft() {
        long caseId = openCase("IN_PROGRESS");
        long first = draftId(createManual(caseId));

        MvcTestResult again = createManual(caseId);

        assertThat(again).hasStatus(HttpStatus.OK);
        assertThat(draftId(again)).isEqualTo(first);
        assertThat(draftCount(caseId)).isEqualTo(1);

        insertGuidance(caseId, first, 0, false);
        MvcTestResult afterSent = createManual(caseId);
        assertThat(afterSent).hasStatus(HttpStatus.CREATED);
        assertThat(draftId(afterSent)).isNotEqualTo(first);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-250 안 보이는 건은 404, 처리할 수 없는 본인 건은 403, 끝난 건은 409이고 저장하지 않는다")
    void rejectsWithoutSaving() {
        HiddenCases hidden = insertHiddenCases();
        for (long id : hidden.caseIds()) {
            assertThat(createManual(id)).hasStatus(HttpStatus.NOT_FOUND);
        }
        long closed = insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, "COMPLETED");
        assertThat(createManual(closed)).hasStatus(HttpStatus.CONFLICT);
        insertSecondHealthManager(companyId(), "colleague@teamwell.test");
        long own = insertApprovedCase(healthAssignment, healthEmployeeId, healthAccountId, "IN_PROGRESS");
        assertThat(createManual(own)).hasStatus(HttpStatus.FORBIDDEN);

        assertThat(count("SELECT COUNT(*) FROM follow_up_drafts WHERE draft_source = 'MANUAL'")).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-251 직접 작성한 안내문을 검토하고 보내면 관리 중이 되고 추가검진·확인 항목이 생기며 이름이 채워진다")
    void manualDraftCanBeSent() {
        long caseId = openCase("PENDING");
        long draftId = draftId(createManual(caseId));
        assertThat(patch("/api/v1/follow-up-drafts/" + draftId, "{\"reviewCompleted\":true}"))
                .hasStatus(HttpStatus.OK);

        MvcTestResult sent = post("/api/v1/follow-up-cases/" + caseId + "/guidances",
                "{\"draftId\":" + draftId + ",\"title\":\"안내(가짜)\",\"needsAdditionalExam\":true}");

        assertThat(sent).hasStatus(HttpStatus.CREATED);
        assertThat(body(sent).path("data").path("caseStatus").asString()).isEqualTo("IN_PROGRESS");
        flush();
        assertThat(count("SELECT COUNT(*) FROM follow_up_checklist_items WHERE follow_up_case_id = ?", caseId))
                .isEqualTo(3);
        assertThat(count("SELECT COUNT(*) FROM exam_assignments WHERE source_follow_up_case_id = ?", caseId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT body FROM notifications WHERE follow_up_case_id = ?", String.class,
                caseId)).contains("테스트직원일").doesNotContain("{employeeName}");
    }
}
