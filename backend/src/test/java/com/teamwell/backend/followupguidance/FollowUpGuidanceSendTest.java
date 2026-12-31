package com.teamwell.backend.followupguidance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.teamwell.backend.followupdraft.DraftTestBase;
import tools.jackson.databind.JsonNode;

/**
 * 사후관리 안내 발송·재안내(API-HEALTH-015) 테스트. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 * 같은 건에 동시에 두 번 보내는 경우(UT-BE-HEALTH-120)는 커밋되는 데이터가 필요해서 따로 둔다.
 */
class FollowUpGuidanceSendTest extends DraftTestBase {

    private static final String TITLE = "건강검진 사후관리 안내(가짜)";

    private MvcTestResult send(long caseId, long draftId, Boolean needsAdditionalExam) {
        String needs = needsAdditionalExam == null ? "" : ",\"needsAdditionalExam\":" + needsAdditionalExam;
        return send(caseId, "{\"draftId\":" + draftId + ",\"title\":\"" + TITLE + "\"" + needs + "}");
    }

    private MvcTestResult send(long caseId, String json) {
        return post("/api/v1/follow-up-cases/" + caseId + "/guidances", json);
    }

    private String caseStatus(long caseId) {
        flush();
        return jdbc.queryForObject("SELECT status FROM follow_up_cases WHERE id = ?", String.class, caseId);
    }

    private int notificationCount(long caseId) {
        flush();
        return count("SELECT COUNT(*) FROM notifications WHERE follow_up_case_id = ?", caseId);
    }

    private int additionalExamCount(long employeeId) {
        flush();
        return count("SELECT COUNT(*) FROM exam_assignments WHERE employee_id = ? AND exam_type = 'ADDITIONAL'",
                employeeId);
    }

    private int checklistCount(long caseId) {
        flush();
        return count("SELECT COUNT(*) FROM follow_up_checklist_items WHERE follow_up_case_id = ?", caseId);
    }

    private boolean isAbsent(JsonNode node) {
        return node.isMissingNode() || node.isNull();
    }

    /** 아무것도 저장하지 않았고 발송기도 부르지 않았다. */
    private void assertNothingSent(long caseId, String expectedStatus) {
        assertThat(notificationCount(caseId)).isZero();
        assertThat(caseStatus(caseId)).isEqualTo(expectedStatus);
        assertThat(fakeDispatcher.calls).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-108 안내 전 건의 첫 발송에 성공하면 알림을 저장하고 SENT, 관리 중, 추가검진 1건이다")
    void firstSendSucceeds() {
        long caseId = openCase("PENDING");
        long draftId = insertDraft(caseId, null, true);

        MvcTestResult result = send(caseId, draftId, true);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        JsonNode data = body(result).path("data");
        assertThat(data.path("deliveryStatus").asString()).isEqualTo("SENT");
        assertThat(data.path("caseStatus").asString()).isEqualTo("IN_PROGRESS");
        long notificationId = data.path("notificationId").longValue();
        assertThat(caseStatus(caseId)).isEqualTo("IN_PROGRESS");

        flush();
        Map<String, Object> notification = jdbc.queryForMap(
                "SELECT follow_up_draft_id, created_by_account_id, notification_type, title FROM notifications "
                        + "WHERE id = ?", notificationId);
        assertThat(((Number) notification.get("follow_up_draft_id")).longValue()).isEqualTo(draftId);
        assertThat(((Number) notification.get("created_by_account_id")).longValue()).isEqualTo(healthAccountId);
        assertThat(notification.get("notification_type")).isEqualTo("FOLLOW_UP_GUIDANCE");
        assertThat(notification.get("title")).isEqualTo(TITLE);
        assertThat(jdbc.queryForObject("SELECT delivery_status FROM notification_deliveries WHERE notification_id = ?",
                String.class, notificationId)).isEqualTo("SENT");
        assertThat(fakeDispatcher.calls).isEqualTo(1);

        // 추가검진: 같은 직원·연도의 ADDITIONAL 1차, 이 건에서 생겼고 제출 기한은 보낸 날로부터 30일 뒤 이후의 평일이다.
        JsonNode additional = data.path("additionalExam");
        assertThat(additionalExamCount(employee1Id)).isEqualTo(1);
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT id, round_no, source_follow_up_case_id, due_on, exam_year FROM exam_assignments "
                        + "WHERE employee_id = ? AND exam_type = 'ADDITIONAL'", employee1Id);
        assertThat(((Number) row.get("id")).longValue()).isEqualTo(additional.path("assignmentId").longValue());
        assertThat(((Number) row.get("round_no")).intValue()).isEqualTo(1);
        assertThat(additional.path("roundNo").intValue()).isEqualTo(1);
        assertThat(((Number) row.get("source_follow_up_case_id")).longValue()).isEqualTo(caseId);
        assertThat(((Number) row.get("exam_year")).intValue()).isEqualTo(year);
        LocalDate dueOn = LocalDate.parse(additional.path("dueOn").asString());
        assertThat(row.get("due_on").toString()).isEqualTo(dueOn.toString());
        LocalDate seoulToday = LocalDate.now(ZoneId.of("Asia/Seoul"));
        assertThat(dueOn).isBetween(seoulToday.plusDays(30), seoulToday.plusDays(33));
        assertThat(dueOn.getDayOfWeek()).isNotIn(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-229 30일째가 공휴일이면 그 뒤 첫 평일을 제출 기한으로 저장한다")
    void holidayMovesSavedDueDate() {
        long caseId = openCase("PENDING");
        long draftId = insertDraft(caseId, null, true);
        LocalDate thirtieth = LocalDate.now(ZoneId.of("Asia/Seoul")).plusDays(30);
        // 30일째가 주말인 날에 돌려도 공휴일 때문에 밀리는지 보이도록, 30일째부터 첫 평일까지를 모두 공휴일로 둔다.
        LocalDate lastHoliday = weekdayFrom(thirtieth);
        jdbc.update("DELETE FROM holidays WHERE holiday_on BETWEEN ? AND ?", thirtieth, thirtieth.plusDays(30));
        for (LocalDate day = thirtieth; !day.isAfter(lastHoliday); day = day.plusDays(1)) {
            jdbc.update("INSERT INTO holidays (holiday_on, name, fetched_at) VALUES (?, '휴일(가짜)', UTC_TIMESTAMP())",
                    day);
        }

        MvcTestResult result = send(caseId, draftId, true);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        LocalDate expected = weekdayFrom(lastHoliday.plusDays(1));
        assertThat(body(result).path("data").path("additionalExam").path("dueOn").asString())
                .isEqualTo(expected.toString());
        flush();
        assertThat(jdbc.queryForObject("SELECT due_on FROM exam_assignments WHERE source_follow_up_case_id = ?",
                LocalDate.class, caseId)).isEqualTo(expected);
    }

    /** date가 평일이면 그날, 주말이면 다음 월요일. */
    private LocalDate weekdayFrom(LocalDate date) {
        LocalDate day = date;
        while (day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY) {
            day = day.plusDays(1);
        }
        return day;
    }

    @Test
    @DisplayName("UT-BE-HEALTH-109 추가검진과 함께 직원 체크리스트 3개를 정해진 순서와 문구로 만든다")
    void createsChecklist() {
        long caseId = openCase("PENDING");
        long draftId = insertDraft(caseId, null, true);

        assertThat(send(caseId, draftId, true)).hasStatus(HttpStatus.CREATED);

        flush();
        List<Map<String, Object>> items = jdbc.queryForList(
                "SELECT sort_order, item_text FROM follow_up_checklist_items WHERE follow_up_case_id = ? "
                        + "ORDER BY sort_order", caseId);
        assertThat(items).hasSize(3);
        assertThat(items.stream().map(item -> item.get("item_text")).toList())
                .containsExactly("병원 예약하기", "확진검사 받기", "결과지 제출하기");
        assertThat(items.stream().map(item -> ((Number) item.get("sort_order")).intValue()).toList())
                .containsExactly(1, 2, 3);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-110 needsAdditionalExam=false면 추가검진·체크리스트 없이 관리 중이 된다")
    void sendWithoutAdditionalExam() {
        long caseId = openCase("PENDING");
        long draftId = insertDraft(caseId, null, true);

        MvcTestResult result = send(caseId, draftId, false);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        JsonNode data = body(result).path("data");
        assertThat(data.path("caseStatus").asString()).isEqualTo("IN_PROGRESS");
        assertThat(isAbsent(data.path("additionalExam"))).isTrue();
        assertThat(caseStatus(caseId)).isEqualTo("IN_PROGRESS");
        assertThat(additionalExamCount(employee1Id)).isZero();
        assertThat(checklistCount(caseId)).isZero();
        assertThat(notificationCount(caseId)).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-111 관리 중 건의 재안내는 새 알림만 보내고 상태·추가검진은 그대로이며 needsAdditionalExam은 필요 없다")
    void resendToInProgressCase() {
        long caseId = openCase("IN_PROGRESS");
        long draftId = insertDraft(caseId, null, true);

        // 값을 안 보내도 되고, true를 보내도 무시한다.
        MvcTestResult first = send(caseId, draftId, null);
        MvcTestResult second = send(caseId, draftId, true);

        assertThat(first).hasStatus(HttpStatus.CREATED);
        assertThat(second).hasStatus(HttpStatus.CREATED);
        assertThat(body(first).path("data").path("caseStatus").asString()).isEqualTo("IN_PROGRESS");
        assertThat(isAbsent(body(first).path("data").path("additionalExam"))).isTrue();
        assertThat(isAbsent(body(second).path("data").path("additionalExam"))).isTrue();
        assertThat(notificationCount(caseId)).isEqualTo(2);
        assertThat(caseStatus(caseId)).isEqualTo("IN_PROGRESS");
        assertThat(additionalExamCount(employee1Id)).isZero();
        assertThat(checklistCount(caseId)).isZero();
        assertThat(fakeDispatcher.calls).isEqualTo(2);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-112 알림 본문은 수정본(없으면 AI 원본)이고 이름 자리표시를 직원 이름으로 바꾼다")
    void bodyUsesEditedOrOriginalWithName() {
        String name = jdbc.queryForObject("SELECT name FROM employees WHERE id = ?", String.class, employee1Id);
        long caseId = openCase("IN_PROGRESS");
        long editedDraft = insertDraft(caseId, "수정본입니다 {employeeName}님(가짜)", true);
        long originalDraft = insertDraft(caseId, null, true);

        long editedNotification = body(send(caseId, editedDraft, null)).path("data").path("notificationId")
                .longValue();
        long originalNotification = body(send(caseId, originalDraft, null)).path("data").path("notificationId")
                .longValue();

        flush();
        assertThat(jdbc.queryForObject("SELECT body FROM notifications WHERE id = ?", String.class,
                editedNotification)).isEqualTo("수정본입니다 " + name + "님(가짜)");
        assertThat(jdbc.queryForObject("SELECT body FROM notifications WHERE id = ?", String.class,
                originalNotification)).isEqualTo("안녕하세요 " + name + "님, 원본(가짜)");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-113 검토 완료 전 초안은 409 INVALID_STATE이고 아무것도 보내지 않는다")
    void notReviewedDraft() {
        long caseId = openCase("PENDING");
        long draftId = insertDraft(caseId, "수정만 한 글(가짜)", false);

        MvcTestResult result = send(caseId, draftId, true);

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        assertThat(errorCode(result)).isEqualTo("INVALID_STATE");
        assertNothingSent(caseId, "PENDING");
        assertThat(additionalExamCount(employee1Id)).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-114 다른 사후관리 건의 초안은 409 INVALID_STATE이다")
    void draftOfAnotherCase() {
        long caseId = openCase("PENDING");
        long otherCaseId = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "IN_PROGRESS");
        long otherDraft = insertDraft(otherCaseId, null, true);

        MvcTestResult result = send(caseId, otherDraft, true);

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        assertThat(errorCode(result)).isEqualTo("INVALID_STATE");
        assertNothingSent(caseId, "PENDING");
        assertThat(notificationCount(otherCaseId)).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-115 완료·취소된 건에는 409 INVALID_STATE이고 아무것도 보내지 않는다")
    void closedCases() {
        long completedCase = openCase("COMPLETED");
        long completedDraft = insertDraft(completedCase, null, true);
        long canceledCase = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "CANCELED");
        long canceledDraft = insertDraft(canceledCase, null, true);

        MvcTestResult completed = send(completedCase, completedDraft, true);
        MvcTestResult canceled = send(canceledCase, canceledDraft, true);

        assertThat(completed).hasStatus(HttpStatus.CONFLICT);
        assertThat(errorCode(completed)).isEqualTo("INVALID_STATE");
        assertThat(canceled).hasStatus(HttpStatus.CONFLICT);
        assertThat(errorCode(canceled)).isEqualTo("INVALID_STATE");
        assertNothingSent(completedCase, "COMPLETED");
        assertNothingSent(canceledCase, "CANCELED");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-116 다른 기업·퇴사한 직원·없는 건과 없는 초안은 404이고 아무것도 보내지 않는다")
    void notFound() {
        HiddenCases hidden = insertHiddenCases();
        long caseId = openCase("PENDING");
        long ownDraft = insertDraft(caseId, null, true);

        long[] caseIds = hidden.caseIds();
        long[] draftIds = hidden.draftIds();
        for (int i = 0; i < caseIds.length; i++) {
            // 건이 숨겨진 경우: 그 건의 초안으로 보내도, 내 초안으로 보내도 404다.
            for (long draftId : new long[] {draftIds[i], ownDraft}) {
                MvcTestResult result = send(caseIds[i], draftId, true);
                assertThat(result).as("건 " + caseIds[i] + " 초안 " + draftId).hasStatus(HttpStatus.NOT_FOUND);
                assertThat(errorCode(result)).isEqualTo("RESOURCE_NOT_FOUND");
            }
            // 건은 보이는데 초안이 숨겨졌거나 없는 경우도 404다.
            MvcTestResult hiddenDraft = send(caseId, draftIds[i], true);
            assertThat(hiddenDraft).as("초안 " + draftIds[i]).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(errorCode(hiddenDraft)).isEqualTo("RESOURCE_NOT_FOUND");
        }

        assertNothingSent(caseId, "PENDING");
        assertThat(notificationCount(hidden.otherCase())).isZero();
        assertThat(notificationCount(hidden.endedCase())).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-117 제목이 없거나 201자이거나 초안이 없거나, 첫 발송인데 병원 검사 여부가 없으면 400이다")
    void invalidRequests() {
        long caseId = openCase("PENDING");
        long draftId = insertDraft(caseId, null, true);

        Map<String, String> invalid = new LinkedHashMap<>();
        invalid.put("제목 없음", "{\"draftId\":" + draftId + ",\"needsAdditionalExam\":true}");
        invalid.put("제목 공백", "{\"draftId\":" + draftId + ",\"title\":\"   \",\"needsAdditionalExam\":true}");
        invalid.put("제목 201자", "{\"draftId\":" + draftId + ",\"title\":\"" + "가".repeat(201)
                + "\",\"needsAdditionalExam\":true}");
        invalid.put("초안 없음", "{\"title\":\"" + TITLE + "\",\"needsAdditionalExam\":true}");
        invalid.put("첫 발송인데 병원 검사 여부 없음", "{\"draftId\":" + draftId + ",\"title\":\"" + TITLE + "\"}");
        invalid.put("병원 검사 여부가 null", "{\"draftId\":" + draftId + ",\"title\":\"" + TITLE
                + "\",\"needsAdditionalExam\":null}");
        invalid.forEach((label, json) -> {
            MvcTestResult result = send(caseId, json);
            assertThat(result).as(label).hasStatus(HttpStatus.BAD_REQUEST);
            assertThat(errorCode(result)).as(label).isEqualTo("VALIDATION_FAILED");
        });

        assertNothingSent(caseId, "PENDING");
        assertThat(additionalExamCount(employee1Id)).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-118 발송에 실패하면 201 FAILED이고 실패 기록만 남기며 상태·추가검진·체크리스트는 그대로다")
    void sendFails() {
        long caseId = openCase("PENDING");
        long draftId = insertDraft(caseId, null, true);
        fakeDispatcher.fail = true;

        MvcTestResult result = send(caseId, draftId, true);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        JsonNode data = body(result).path("data");
        assertThat(data.path("deliveryStatus").asString()).isEqualTo("FAILED");
        assertThat(data.path("caseStatus").asString()).isEqualTo("PENDING");
        assertThat(isAbsent(data.path("additionalExam"))).isTrue();
        assertThat(notificationCount(caseId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT delivery_status FROM notification_deliveries WHERE notification_id = ?",
                String.class, data.path("notificationId").longValue())).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT failure_reason FROM notification_deliveries WHERE notification_id = ?",
                String.class, data.path("notificationId").longValue())).isEqualTo("발송 실패(테스트)");
        assertThat(caseStatus(caseId)).isEqualTo("PENDING");
        assertThat(additionalExamCount(employee1Id)).isZero();
        assertThat(checklistCount(caseId)).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-119 실패한 뒤 다시 보내 성공하면 그때 관리 중이 되고 추가검진을 한 번 만든다")
    void retryAfterFailure() {
        long caseId = openCase("PENDING");
        long draftId = insertDraft(caseId, null, true);
        fakeDispatcher.fail = true;
        assertThat(send(caseId, draftId, true)).hasStatus(HttpStatus.CREATED);
        fakeDispatcher.fail = false;

        MvcTestResult retry = send(caseId, draftId, true);

        assertThat(retry).hasStatus(HttpStatus.CREATED);
        JsonNode data = body(retry).path("data");
        assertThat(data.path("deliveryStatus").asString()).isEqualTo("SENT");
        assertThat(data.path("caseStatus").asString()).isEqualTo("IN_PROGRESS");
        assertThat(isAbsent(data.path("additionalExam"))).isFalse();
        assertThat(notificationCount(caseId)).isEqualTo(2);
        assertThat(additionalExamCount(employee1Id)).isEqualTo(1);
        assertThat(checklistCount(caseId)).isEqualTo(3);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-121 추가검진 차수는 같은 직원·연도의 다음 번호이고 다른 직원의 추가검진은 세지 않는다")
    void roundNumberContinues() {
        long caseId = openCase("PENDING");
        long draftId = insertDraft(caseId, null, true);
        insertAdditionalAssignment(employee1Id, 1, "2026-10-01", null);
        insertAdditionalAssignment(employee2Id, 1, "2026-10-01", null);
        insertAdditionalAssignment(employee2Id, 2, "2026-10-02", null);
        insertAdditionalAssignment(employee2Id, 3, "2026-10-03", null);

        MvcTestResult result = send(caseId, draftId, true);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(body(result).path("data").path("additionalExam").path("roundNo").intValue()).isEqualTo(2);
        flush();
        assertThat(count("SELECT COUNT(*) FROM exam_assignments WHERE employee_id = ? AND exam_type = 'ADDITIONAL' "
                + "AND round_no = 2 AND source_follow_up_case_id = ?", employee1Id, caseId)).isEqualTo(1);
    }
}
