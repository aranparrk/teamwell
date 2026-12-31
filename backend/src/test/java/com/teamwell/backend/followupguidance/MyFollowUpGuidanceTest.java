package com.teamwell.backend.followupguidance;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.teamwell.backend.followupdraft.DraftTestBase;
import tools.jackson.databind.JsonNode;

/**
 * 임직원 본인의 사후관리 안내 목록·상세(API-EMP-011, 012)와 실천 항목 체크(API-EMP-013) 테스트. MySQL이 필요하다.
 * 모든 값은 명백한 가짜다(COM-08).
 */
class MyFollowUpGuidanceTest extends DraftTestBase {

    private static final String LIST = "/api/v1/employees/me/follow-up-guidances";
    private static final String ITEMS = "/api/v1/employees/me/checklist-items/";
    private static final String DONE_AT = "2026-12-02 03:04:05";

    @Autowired
    private EntityManager entityManager;

    private String employeeToken;

    @BeforeEach
    void loginEmployee() {
        employeeToken = login(EMPLOYEE1_EMAIL);
    }

    @Test
    @DisplayName("UT-BE-EMP-031 발송된 본인 안내를 최신순으로 주고 실천 항목 완료 수를 센다")
    void listsSentGuidances() {
        long caseId = openCase("IN_PROGRESS");
        insertItem(caseId, 1, DONE_AT);
        insertItem(caseId, 2, null);
        long older = insertGuidance(caseId, null, 3, true);
        long newer = insertGuidance(caseId, null, 1, false);

        JsonNode data = data(get(LIST, employeeToken));

        assertThat(data.path("totalCount").asInt()).isEqualTo(2);
        JsonNode first = data.path("items").get(0);
        assertThat(first.path("notificationId").asLong()).isEqualTo(newer);
        assertThat(first.path("caseId").asLong()).isEqualTo(caseId);
        assertThat(first.path("caseStatus").asString()).isEqualTo("IN_PROGRESS");
        assertThat(first.path("readAt").isNull()).isTrue();
        assertThat(first.path("sentAt").asString()).endsWith("Z");
        assertThat(first.path("checklistTotal").asInt()).isEqualTo(2);
        assertThat(first.path("checklistCompleted").asInt()).isEqualTo(1);
        assertThat(data.path("items").get(1).path("notificationId").asLong()).isEqualTo(older);
        assertThat(data.path("items").get(1).path("readAt").isNull()).isFalse();

        JsonNode oldestFirst = data(get(LIST + "?sort=sentAt,asc&size=1", employeeToken));
        assertThat(oldestFirst.path("items").get(0).path("notificationId").asLong()).isEqualTo(older);
        assertThat(oldestFirst.path("totalPages").asInt()).isEqualTo(2);
    }

    @Test
    @DisplayName("UT-BE-EMP-032 발송 실패만 있는 안내와 다른 사람의 안내는 목록과 상세에 나오지 않는다")
    void hidesUnsentAndOthers() {
        long caseId = openCase("IN_PROGRESS");
        long failed = insertFailedGuidance(caseId, insertDraft(caseId));
        long others = insertGuidance(
                insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "IN_PROGRESS"), null, 1, false);

        assertThat(data(get(LIST, employeeToken)).path("items")).isEmpty();
        assertError(get(LIST + "/" + failed, employeeToken), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
        assertError(get(LIST + "/" + others, employeeToken), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
        assertError(get(LIST + "/999999999", employeeToken), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
    }

    @Test
    @DisplayName("UT-BE-EMP-033 제목 검색과 쪽 범위·정렬 값을 지킨다")
    void searchesAndChecksRange() {
        insertGuidance(openCase("IN_PROGRESS"), null, 1, false);

        assertThat(data(get(LIST + "?keyword=안내&size=100", employeeToken)).path("totalCount").asInt()).isEqualTo(1);
        assertThat(data(get(LIST + "?keyword=%25", employeeToken)).path("totalCount").asInt()).isZero();
        assertError(get(LIST + "?size=101", employeeToken), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertError(get(LIST + "?sort=title", employeeToken), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
    }

    @Test
    @DisplayName("UT-BE-EMP-034 상세는 본문과 순서대로 된 체크리스트를 주고 지정 사유는 주지 않으며 읽음 처리도 하지 않는다")
    void showsDetail() {
        long caseId = openCase("IN_PROGRESS");
        long second = insertItem(caseId, 2, null);
        long first = insertItem(caseId, 1, DONE_AT);
        long id = insertGuidance(caseId, null, 1, false);

        MvcTestResult result = get(LIST + "/" + id, employeeToken);

        JsonNode data = data(result);
        assertThat(data.path("title").asString()).isEqualTo("안내(가짜)");
        assertThat(data.path("body").asString()).isEqualTo("본문(가짜)");
        assertThat(data.path("caseStatus").asString()).isEqualTo("IN_PROGRESS");
        JsonNode items = data.path("checklistItems");
        assertThat(items.get(0).path("itemId").asLong()).isEqualTo(first);
        assertThat(items.get(0).path("text").asString()).isEqualTo("실천 항목 1(가짜)");
        assertThat(items.get(0).path("completedAt").asString()).isEqualTo("2026-12-02T03:04:05Z");
        assertThat(items.get(1).path("itemId").asLong()).isEqualTo(second);
        assertThat(items.get(1).path("completedAt").isNull()).isTrue();
        assertThat(data.toString()).doesNotContain("지정 사유");
        assertThat(count("SELECT COUNT(*) FROM notifications WHERE id = ? AND read_at IS NOT NULL", id)).isZero();
    }

    @Test
    @DisplayName("UT-BE-EMP-035 체크리스트가 없는 안내는 0개와 빈 배열로 준다")
    void allowsNoChecklist() {
        long id = insertGuidance(openCase("IN_PROGRESS"), null, 1, false);

        assertThat(data(get(LIST, employeeToken)).path("items").get(0).path("checklistTotal").asInt()).isZero();
        JsonNode items = data(get(LIST + "/" + id, employeeToken)).path("checklistItems");
        assertThat(items.isArray()).isTrue();
        assertThat(items).isEmpty();
    }

    @Test
    @DisplayName("UT-BE-EMP-036 실천 항목을 완료하고 해제하며 모두 완료해도 사후관리는 끝나지 않는다")
    void checksAndUnchecks() {
        long caseId = openCase("IN_PROGRESS");
        long itemId = insertItem(caseId, 1, null);

        JsonNode done = data(check(itemId, "{\"completed\":true}"));
        assertThat(done.path("itemId").asLong()).isEqualTo(itemId);
        assertThat(done.path("completedAt").asString()).endsWith("Z");
        assertThat(completedCount(itemId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM follow_up_cases WHERE id = ?", String.class, caseId))
                .isEqualTo("IN_PROGRESS");

        assertThat(data(check(itemId, "{\"completed\":false}")).path("completedAt").isNull()).isTrue();
        assertThat(completedCount(itemId)).isZero();
    }

    @Test
    @DisplayName("UT-BE-EMP-037 같은 값을 다시 보내면 기존 완료 시각을 그대로 준다")
    void repeatsSafely() {
        long caseId = openCase("IN_PROGRESS");
        long done = insertItem(caseId, 1, DONE_AT);
        long open = insertItem(caseId, 2, null);

        assertThat(data(check(done, "{\"completed\":true}")).path("completedAt").asString())
                .isEqualTo("2026-12-02T03:04:05Z");
        assertThat(data(check(open, "{\"completed\":false}")).path("completedAt").isNull()).isTrue();
    }

    @ParameterizedTest(name = "UT-BE-EMP-038 [{index}] {0}")
    @ValueSource(strings = {"COMPLETED", "CANCELED"})
    @DisplayName("UT-BE-EMP-038 종료·취소된 사후관리의 항목은 409로 막고 값을 바꾸지 않는다")
    void blocksClosedCase(String status) {
        long itemId = insertItem(openCase(status), 1, null);

        assertError(check(itemId, "{\"completed\":true}"), HttpStatus.CONFLICT, "INVALID_STATE");
        assertThat(completedCount(itemId)).isZero();
    }

    @Test
    @DisplayName("UT-BE-EMP-039 완료 값이 없으면 400, 다른 사람 항목은 404, 로그인 안 하면 401, 소속이 끝나면 403")
    void rejectsBadRequests() {
        long mine = insertItem(openCase("IN_PROGRESS"), 1, null);
        long others = insertItem(
                insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "IN_PROGRESS"), 1, null);

        assertError(check(mine, "{}"), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertError(check(others, "{\"completed\":true}"), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
        assertThat(completedCount(others)).isZero();
        assertError(mvc.get().uri(LIST).exchange(), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");

        // 앞 요청이 읽어 둔 직원 정보가 남아 있으면 바뀐 소속이 보이지 않으므로 비우고 다시 읽게 한다.
        endEmployee(employee1Id);
        entityManager.clear();
        assertError(get(LIST, employeeToken), HttpStatus.FORBIDDEN, "FORBIDDEN");
    }

    private long insertItem(long caseId, int sortOrder, String completedAt) {
        jdbc.update("INSERT INTO follow_up_checklist_items (follow_up_case_id, sort_order, item_text, completed_at) "
                + "VALUES (?, ?, ?, ?)", caseId, sortOrder, "실천 항목 " + sortOrder + "(가짜)", completedAt);
        return lastInsertId();
    }

    private int completedCount(long itemId) {
        return count("SELECT COUNT(completed_at) FROM follow_up_checklist_items WHERE id = ?", itemId);
    }

    private MvcTestResult check(long itemId, String json) {
        return mvc.patch().uri(ITEMS + itemId).header(HttpHeaders.AUTHORIZATION, "Bearer " + employeeToken)
                .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private JsonNode data(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.OK);
        return body(result).path("data");
    }

    private void assertError(MvcTestResult result, HttpStatus expected, String code) {
        assertThat(result).hasStatus(expected);
        assertThat(errorCode(result)).isEqualTo(code);
    }
}
