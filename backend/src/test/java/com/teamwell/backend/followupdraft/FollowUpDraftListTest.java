package com.teamwell.backend.followupdraft;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 안내 초안 목록(API-HEALTH-012) 테스트. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 */
class FollowUpDraftListTest extends DraftTestBase {

    private List<Long> draftIds(MvcTestResult result) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode item : body(result).path("data").path("items")) {
            ids.add(item.path("draftId").longValue());
        }
        return ids;
    }

    @Test
    @DisplayName("UT-BE-HEALTH-088 목록은 같은 기업 초안을 최신순으로 이름·검토 시각·발송 여부와 함께 준다")
    void listsDraftsNewestFirst() {
        long case1 = openCase("PENDING");
        long case2 = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "IN_PROGRESS");
        long older = insertDraft(case1, null, false);
        long newer = insertDraft(case2, null, true);
        jdbc.update("UPDATE follow_up_drafts SET created_at = '2026-12-10 01:00:00' WHERE id = ?", older);
        jdbc.update("UPDATE follow_up_drafts SET created_at = '2026-12-11 01:00:00' WHERE id = ?", newer);
        insertGuidance(case2, newer, 1, false);

        MvcTestResult result = get("/api/v1/follow-up-drafts");

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = body(result).path("data");
        assertThat(draftIds(result)).containsExactly(newer, older);
        JsonNode first = data.path("items").path(0);
        assertThat(first.path("caseId").longValue()).isEqualTo(case2);
        assertThat(first.path("employeeName").asString()).isEqualTo("테스트직원이");
        assertThat(first.path("createdAt").asString()).isEqualTo("2026-12-11T01:00:00Z");
        assertThat(first.path("reviewedAt").isNull()).isFalse();
        assertThat(first.path("sent").asBoolean()).isTrue();
        JsonNode second = data.path("items").path(1);
        assertThat(second.path("reviewedAt").isNull()).isTrue();
        assertThat(second.path("sent").asBoolean()).isFalse();
        assertThat(data.path("page").intValue()).isZero();
        assertThat(data.path("size").intValue()).isEqualTo(10);
        assertThat(data.path("totalCount").longValue()).isEqualTo(2);
        assertThat(data.path("totalPages").intValue()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-089 unsent=true면 발송 성공이 없는 초안만 주고 발송 실패만 있는 초안은 포함한다")
    void unsentFilterKeepsDraftsWithoutSuccessfulSend() {
        long caseId = openCase("IN_PROGRESS");
        long sent = insertDraft(caseId, null, true);
        long never = insertDraft(caseId, null, false);
        long failedOnly = insertDraft(caseId, null, true);
        insertGuidance(caseId, sent, 1, false);
        insertFailedGuidance(caseId, failedOnly);

        MvcTestResult unsent = get("/api/v1/follow-up-drafts?unsent=true");
        MvcTestResult all = get("/api/v1/follow-up-drafts");

        assertThat(draftIds(unsent)).containsExactlyInAnyOrder(never, failedOnly);
        assertThat(draftIds(all)).containsExactlyInAnyOrder(sent, never, failedOnly);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-090 unsent=true면 완료·취소된 건의 초안은 빼고 필터가 없으면 포함한다")
    void unsentFilterDropsClosedCases() {
        long open = openCase("PENDING");
        long completed = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "COMPLETED");
        long openDraft = insertDraft(open, null, false);
        long completedDraft = insertDraft(completed, null, false);

        assertThat(draftIds(get("/api/v1/follow-up-drafts?unsent=true"))).containsExactly(openDraft);
        assertThat(draftIds(get("/api/v1/follow-up-drafts"))).containsExactlyInAnyOrder(openDraft, completedDraft);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-091 caseId로 한 사후관리 건의 초안만 거를 수 있다")
    void filtersByCase() {
        long case1 = openCase("PENDING");
        long case2 = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "PENDING");
        long draft1 = insertDraft(case1, null, false);
        insertDraft(case2, null, false);

        assertThat(draftIds(get("/api/v1/follow-up-drafts?caseId=" + case1))).containsExactly(draft1);
        assertThat(draftIds(get("/api/v1/follow-up-drafts?caseId=999999999"))).isEmpty();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-092 다른 기업·퇴사한 직원의 초안은 목록에서 빠진다")
    void hiddenDraftsAreExcluded() {
        long visibleCase = openCase("PENDING");
        long visible = insertDraft(visibleCase, null, false);
        insertHiddenCases();

        assertThat(draftIds(get("/api/v1/follow-up-drafts"))).containsExactly(visible);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-093 page·size가 범위를 벗어나면 400이고 결과가 없으면 빈 목록 200이다")
    void validatesPagingAndAllowsEmptyList() {
        for (String query : new String[] {"size=0", "size=101", "page=-1"}) {
            MvcTestResult result = get("/api/v1/follow-up-drafts?" + query);
            assertThat(result).as(query).hasStatus(HttpStatus.BAD_REQUEST);
            assertThat(errorCode(result)).isEqualTo("VALIDATION_FAILED");
        }

        MvcTestResult empty = get("/api/v1/follow-up-drafts");

        assertThat(empty).hasStatus(HttpStatus.OK);
        assertThat(body(empty).path("data").path("items").isEmpty()).isTrue();
        assertThat(body(empty).path("data").path("totalCount").longValue()).isZero();
        assertThat(body(empty).path("data").path("totalPages").intValue()).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-094 목록을 열어도 열람 기록을 남기지 않는다")
    void listDoesNotWriteAccessLog() {
        insertDraft(openCase("PENDING"), null, false);

        assertThat(get("/api/v1/follow-up-drafts")).hasStatus(HttpStatus.OK);

        assertThat(totalAccessLogCount()).isZero();
    }
}
