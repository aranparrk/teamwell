package com.teamwell.backend.followupdraft;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import com.teamwell.backend.examsubmission.JudgmentCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * AI 안내 초안 생성(API-HEALTH-011) 테스트. MySQL이 필요하다. AI는 가짜로 바꿔 끼운다. 모든 값은 명백한 가짜다(COM-08).
 */
@ExtendWith(OutputCaptureExtension.class)
class FollowUpDraftCreateTest extends DraftTestBase {

    private MvcTestResult createDraft(long caseId) {
        return post("/api/v1/follow-up-cases/" + caseId + "/drafts", "");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-080 안내 전 건에서 초안을 만들면 201과 AI 요약·원본·참고 근거를 저장하고 열람 기록은 남기지 않는다")
    void createsDraftForPendingCase() {
        long caseId = openCase("PENDING");

        MvcTestResult result = createDraft(caseId);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        JsonNode data = body(result).path("data");
        assertThat(data.path("aiSummary").asString()).isEqualTo("요약(가짜)");
        assertThat(data.path("generatedBody").asString()).isEqualTo(FakeDraftGenerator.BODY);
        assertThat(data.path("sourceReferences").path(0).path("title").asString()).isEqualTo("가짜 지침");
        assertThat(data.path("createdAt").asString()).endsWith("Z");

        var row = jdbc.queryForMap("SELECT * FROM follow_up_drafts WHERE id = ?", data.path("draftId").longValue());
        assertThat(row.get("follow_up_case_id")).isEqualTo(caseId);
        assertThat(row.get("generated_body")).isEqualTo(FakeDraftGenerator.BODY);
        assertThat(row.get("edited_body")).isNull();
        assertThat(row.get("reviewed_at")).isNull();
        assertThat(row.get("source_references").toString()).contains("가짜 지침");
        assertThat(totalAccessLogCount()).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-081 관리 중 건에서도 초안을 만들 수 있고 다시 만들면 새 초안이 쌓인다")
    void repeatedCreationStacksNewDrafts() {
        long caseId = openCase("IN_PROGRESS");

        MvcTestResult first = createDraft(caseId);
        MvcTestResult second = createDraft(caseId);

        assertThat(first).hasStatus(HttpStatus.CREATED);
        assertThat(second).hasStatus(HttpStatus.CREATED);
        assertThat(body(first).path("data").path("draftId").longValue())
                .isNotEqualTo(body(second).path("data").path("draftId").longValue());
        assertThat(draftCount(caseId)).isEqualTo(2);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-082 AI에는 판정과 검사 수치만 보내고 이름·사번·종합 소견은 보내지 않으며 60초를 넘겨 준다")
    void sendsOnlyJudgmentsAndValuesToAi() {
        long submission = insertApprovedSubmission(employee1Assignment, employee1AccountId, "2026-12-01 01:00:00",
                "GENERAL_DISEASE_SUSPECTED", "UNDER_TREATMENT");
        insertResultItem(submission);
        long caseId = insertCase(employee1Assignment, submission, employee1Id, "PENDING");

        assertThat(createDraft(caseId)).hasStatus(HttpStatus.CREATED);

        DraftGenerationRequest sent = fakeAi.lastRequest;
        assertThat(sent.judgments()).containsExactly(JudgmentCode.GENERAL_DISEASE_SUSPECTED,
                JudgmentCode.UNDER_TREATMENT);
        assertThat(sent.items()).hasSize(1);
        assertThat(sent.items().get(0).code()).isEqualTo("FBS");
        assertThat(sent.items().get(0).numericValue()).isEqualByComparingTo("110");
        assertThat(sent.items().get(0).unit()).isEqualTo("mg/dL");
        String sentText = objectMapper.writeValueAsString(sent);
        assertThat(sentText).doesNotContain("테스트직원일").doesNotContain("TEST-0003").doesNotContain("예시 소견");
        assertThat(fakeAi.lastTimeout).isEqualTo(Duration.ofSeconds(60));
    }

    @Test
    @DisplayName("UT-BE-HEALTH-083 AI가 실패하거나 안내문 없이 답하면 503 SERVICE_UNAVAILABLE이고 아무것도 저장하지 않는다")
    void failedAiSavesNothing() {
        long caseId = openCase("PENDING");

        fakeAi.mode = FakeDraftGenerator.Mode.FAIL;
        MvcTestResult failed = createDraft(caseId);
        fakeAi.mode = FakeDraftGenerator.Mode.EMPTY_BODY;
        MvcTestResult empty = createDraft(caseId);

        assertThat(failed).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(errorCode(failed)).isEqualTo("SERVICE_UNAVAILABLE");
        assertThat(empty).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(errorCode(empty)).isEqualTo("SERVICE_UNAVAILABLE");
        assertThat(draftCount(caseId)).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-084 시간 초과 오류가 나면 503 SERVICE_UNAVAILABLE이고 아무것도 저장하지 않는다")
    void timedOutAiSavesNothing() {
        long caseId = openCase("PENDING");
        fakeAi.mode = FakeDraftGenerator.Mode.TIME_OUT;

        MvcTestResult result = createDraft(caseId);

        assertThat(result).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(errorCode(result)).isEqualTo("SERVICE_UNAVAILABLE");
        assertThat(draftCount(caseId)).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-085 완료·취소된 건은 409 INVALID_STATE이고 AI를 부르지 않는다")
    void closedCasesAreConflicts() {
        for (String status : new String[] {"COMPLETED", "CANCELED"}) {
            long assignment = status.equals("COMPLETED") ? employee1Assignment : employee2Assignment;
            long employee = status.equals("COMPLETED") ? employee1Id : employee2Id;
            long account = status.equals("COMPLETED") ? employee1AccountId : employee2AccountId;
            long caseId = insertApprovedCase(assignment, employee, account, status);

            MvcTestResult result = createDraft(caseId);

            assertThat(result).as(status).hasStatus(HttpStatus.CONFLICT);
            assertThat(errorCode(result)).isEqualTo("INVALID_STATE");
            assertThat(draftCount(caseId)).isZero();
        }
        assertThat(fakeAi.calls).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-086 다른 기업·퇴사한 직원·없는 건은 404이고 AI를 부르지 않는다")
    void hiddenCasesAreNotFound() {
        HiddenCases hidden = insertHiddenCases();

        for (long id : hidden.caseIds()) {
            MvcTestResult result = createDraft(id);
            assertThat(result).as("case " + id).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(errorCode(result)).isEqualTo("RESOURCE_NOT_FOUND");
        }
        assertThat(fakeAi.calls).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-087 건강정보가 든 AI 요청·응답 내용은 성공할 때도 실패할 때도 로그에 남지 않는다")
    void aiContentIsNotLogged(CapturedOutput output) {
        long submission = insertApprovedSubmission(employee1Assignment, employee1AccountId, "2026-12-01 01:00:00",
                "GENERAL_DISEASE_SUSPECTED");
        insertResultItem(submission);
        long caseId = insertCase(employee1Assignment, submission, employee1Id, "PENDING");

        assertThat(createDraft(caseId)).hasStatus(HttpStatus.CREATED);
        fakeAi.mode = FakeDraftGenerator.Mode.FAIL;
        assertThat(createDraft(caseId)).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);

        String logged = output.getAll();
        assertThat(logged).doesNotContain(FakeDraftGenerator.BODY_MARKER)
                .doesNotContain(FakeDraftGenerator.FAILURE_MARKER)
                .doesNotContain("공복혈당").doesNotContain("테스트직원일");
        // 실패 사실 자체는 기록에 남는다(내용 없이).
        assertThat(logged).contains("AI 안내 초안 생성에 실패했습니다");
    }
}
