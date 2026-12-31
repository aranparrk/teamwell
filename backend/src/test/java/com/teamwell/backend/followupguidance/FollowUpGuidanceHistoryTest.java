package com.teamwell.backend.followupguidance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.teamwell.backend.followupdraft.DraftTestBase;
import tools.jackson.databind.JsonNode;

/**
 * 안내 발송 이력 목록(API-HEALTH-017)·상세(API-HEALTH-018) 테스트. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 */
class FollowUpGuidanceHistoryTest extends DraftTestBase {

    private static final String LIST = "/api/v1/follow-up-guidances";

    /** 만든 지 daysAgo일 된 안내. sentDaysAgo가 null이면 발송 실패만 있고, read가 true면 직원이 열었다. */
    private long guidance(long caseId, int createdDaysAgo, Integer sentDaysAgo, boolean read) {
        long draftId = insertDraft(caseId, null, true);
        long notificationId = sentDaysAgo == null ? insertFailedGuidance(caseId, draftId)
                : insertGuidance(caseId, draftId, sentDaysAgo, read);
        jdbc.update("UPDATE notifications SET created_at = UTC_TIMESTAMP() - INTERVAL ? DAY WHERE id = ?",
                createdDaysAgo, notificationId);
        return notificationId;
    }

    private JsonNode data(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.OK);
        return body(result).path("data");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-156 실패한 안내도 목록에 FAILED로 나오고 건수·확인율에는 성공한 건만 센다")
    void failedGuidanceListedButNotCounted() {
        long caseId = openCase("IN_PROGRESS");
        long other = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "IN_PROGRESS");
        long readOne = guidance(caseId, 2, 2, true);
        long unreadOne = guidance(caseId, 1, 1, false);
        long failedOne = guidance(other, 0, null, false);

        JsonNode data = data(get(LIST));

        JsonNode counts = data.path("counts");
        assertThat(counts.path("sent").asInt()).isEqualTo(2);
        assertThat(counts.path("read").asInt()).isEqualTo(1);
        assertThat(counts.path("unread").asInt()).isEqualTo(1);
        assertThat(counts.path("readRate").asDouble()).isEqualTo(0.5);
        assertThat(data.path("totalCount").asInt()).isEqualTo(3);
        assertThat(data.path("items")).hasSize(3);
        // 최근 만든 것이 먼저다.
        assertThat(data.path("items").get(0).path("notificationId").longValue()).isEqualTo(failedOne);
        JsonNode failed = data.path("items").get(0);
        assertThat(failed.path("deliveryStatus").asString()).isEqualTo("FAILED");
        assertThat(failed.path("sentAt").isNull()).isTrue();
        assertThat(failed.path("caseStatus").asString()).isEqualTo("IN_PROGRESS");
        JsonNode read = data.path("items").get(2);
        assertThat(read.path("notificationId").longValue()).isEqualTo(readOne);
        assertThat(read.path("deliveryStatus").asString()).isEqualTo("SENT");
        assertThat(read.path("readAt").isNull()).isFalse();
        assertThat(data.path("items").get(1).path("notificationId").longValue()).isEqualTo(unreadOne);
        assertThat(data.path("items").get(1).path("readAt").isNull()).isTrue();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-157 발송에 성공한 건이 없으면 확인율은 null이고 실패한 건만 목록에 있다")
    void noSentMeansNullReadRate() {
        guidance(openCase("PENDING"), 0, null, false);

        JsonNode data = data(get(LIST));

        assertThat(data.path("counts").path("sent").asInt()).isZero();
        assertThat(data.path("counts").path("readRate").isNull()).isTrue();
        assertThat(data.path("items")).hasSize(1);
        JsonNode empty = data(get(LIST + "?keyword=없는이름(가짜)"));
        assertThat(empty.path("items")).isEmpty();
        assertThat(empty.path("totalCount").asInt()).isZero();
        assertThat(empty.path("totalPages").asInt()).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-158 기간을 안 주면 최근 30일이고, from·to를 주면 그 한국 날짜 안만 나온다")
    void periodFilter() {
        long caseId = openCase("IN_PROGRESS");
        long recent = guidance(caseId, 5, 5, false);
        guidance(caseId, 40, 40, false);

        JsonNode byDefault = data(get(LIST));
        assertThat(byDefault.path("items")).hasSize(1);
        assertThat(byDefault.path("items").get(0).path("notificationId").longValue()).isEqualTo(recent);

        String today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).toString();
        String from = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).minusDays(60).toString();
        JsonNode wide = data(get(LIST + "?from=" + from + "&to=" + today));
        assertThat(wide.path("items")).hasSize(2);
        assertThat(wide.path("counts").path("sent").asInt()).isEqualTo(2);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-159 날짜 형식이 틀리거나 시작일이 종료일보다 늦으면 400이다")
    void invalidPeriodIsBadRequest() {
        assertThat(get(LIST + "?from=2026-13-40")).hasStatus(HttpStatus.BAD_REQUEST);
        MvcTestResult reversed = get(LIST + "?from=2026-12-31&to=2026-12-01");
        assertThat(reversed).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(errorCode(reversed)).isEqualTo("VALIDATION_FAILED");
        assertThat(get(LIST + "?readStatus=BOGUS")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(get(LIST + "?size=0")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-160 열람 상태·발송 상태·7일 미열람·이름 또는 사번으로 거르고 건수는 기간만 따른다")
    void filters() {
        long caseId = openCase("IN_PROGRESS");
        long other = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "IN_PROGRESS");
        long readOne = guidance(caseId, 10, 10, true);
        long oldUnread = guidance(caseId, 9, 9, false);
        long freshUnread = guidance(other, 1, 1, false);
        long failed = guidance(other, 0, null, false);

        assertThat(ids(data(get(LIST + "?readStatus=READ")))).containsExactly(readOne);
        assertThat(ids(data(get(LIST + "?readStatus=UNREAD")))).containsExactly(freshUnread, oldUnread);
        assertThat(ids(data(get(LIST + "?deliveryStatus=FAILED")))).containsExactly(failed);
        assertThat(ids(data(get(LIST + "?deliveryStatus=SENT")))).containsExactly(freshUnread, oldUnread, readOne);
        assertThat(ids(data(get(LIST + "?unreadOver7Days=true")))).containsExactly(oldUnread);

        String employeeNo = jdbc.queryForObject("SELECT employee_no FROM employees WHERE id = ?", String.class,
                employee2Id);
        JsonNode byNo = data(get(LIST + "?keyword=" + employeeNo.toLowerCase()));
        assertThat(ids(byNo)).containsExactly(failed, freshUnread);
        // 거른 목록이어도 건수는 기간 안의 성공 건 전체다.
        assertThat(byNo.path("counts").path("sent").asInt()).isEqualTo(3);
        assertThat(byNo.path("counts").path("read").asInt()).isEqualTo(1);
        // %는 모든 글자가 아니라 글자 그대로 찾는다.
        assertThat(data(get(LIST + "?keyword=%25")).path("items")).isEmpty();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-161 다른 기업·퇴사 직원의 안내는 목록과 건수에 나오지 않는다")
    void hiddenGuidancesAreExcluded() {
        HiddenCases hidden = insertHiddenCases();
        long mine = guidance(openCase("IN_PROGRESS"), 1, 1, false);
        guidance(hidden.otherCase(), 1, 1, true);
        guidance(hidden.endedCase(), 1, 1, true);

        JsonNode data = data(get(LIST));

        assertThat(ids(data)).containsExactly(mine);
        assertThat(data.path("counts").path("sent").asInt()).isEqualTo(1);
        assertThat(data.path("counts").path("read").asInt()).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-162 쪽을 나눠 주고 목록을 봐도 열람 기록은 남지 않는다")
    void paging() {
        long caseId = openCase("IN_PROGRESS");
        for (int i = 0; i < 3; i++) {
            guidance(caseId, i, i, false);
        }
        int logsBefore = totalAccessLogCount();

        JsonNode first = data(get(LIST + "?size=2&page=0"));
        JsonNode second = data(get(LIST + "?size=2&page=1"));

        assertThat(first.path("items")).hasSize(2);
        assertThat(second.path("items")).hasSize(1);
        assertThat(first.path("totalCount").asInt()).isEqualTo(3);
        assertThat(first.path("totalPages").asInt()).isEqualTo(2);
        assertThat(second.path("page").asInt()).isEqualTo(1);
        assertThat(totalAccessLogCount()).isEqualTo(logsBefore);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-163 상세는 실제 보낸 본문과 발송 시도를 오래된 순으로 주고 열람 기록(상세)을 한 줄 남긴다")
    void detailWithAttemptsAndAccessLog() {
        long caseId = openCase("IN_PROGRESS");
        long notificationId = guidance(caseId, 1, null, false);
        jdbc.update("UPDATE notification_deliveries SET attempted_at = UTC_TIMESTAMP() - INTERVAL 2 HOUR "
                + "WHERE notification_id = ?", notificationId);
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status, attempted_at) "
                + "VALUES (?, 'SENT', UTC_TIMESTAMP() - INTERVAL 1 HOUR)", notificationId);
        long submissionId = jdbc.queryForObject("SELECT exam_submission_id FROM follow_up_cases WHERE id = ?",
                Long.class, caseId);
        int viewLogsBefore = accessLogCount("VIEW_RESULT");

        MvcTestResult result = get(LIST + "/" + notificationId);

        JsonNode data = data(result);
        assertThat(data.path("notificationId").longValue()).isEqualTo(notificationId);
        assertThat(data.path("caseId").longValue()).isEqualTo(caseId);
        assertThat(data.path("caseStatus").asString()).isEqualTo("IN_PROGRESS");
        assertThat(data.path("title").asString()).isEqualTo("안내(가짜)");
        assertThat(data.path("body").asString()).isEqualTo("본문(가짜)");
        assertThat(data.path("createdByName").asString())
                .isEqualTo(jdbc.queryForObject("SELECT e.name FROM accounts a JOIN employees e ON e.id = a.employee_id "
                        + "WHERE a.id = ?", String.class, healthAccountId));
        assertThat(data.path("deliveries")).hasSize(2);
        assertThat(data.path("deliveries").get(0).path("deliveryStatus").asString()).isEqualTo("FAILED");
        assertThat(data.path("deliveries").get(0).path("failureReason").asString()).isEqualTo("실패(가짜)");
        assertThat(data.path("deliveries").get(1).path("deliveryStatus").asString()).isEqualTo("SENT");
        assertThat(data.path("deliveries").get(1).path("failureReason").isNull()).isTrue();
        assertThat(accessLogCount("VIEW_RESULT")).isEqualTo(viewLogsBefore + 1);
        var log = jdbc.queryForMap("SELECT actor_account_id, subject_employee_id, exam_submission_id "
                + "FROM health_data_access_logs ORDER BY id DESC LIMIT 1");
        assertThat(((Number) log.get("actor_account_id")).longValue()).isEqualTo(healthAccountId);
        assertThat(((Number) log.get("subject_employee_id")).longValue()).isEqualTo(employee1Id);
        assertThat(((Number) log.get("exam_submission_id")).longValue()).isEqualTo(submissionId);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-164 보건 담당자가 상세를 열어도 직원의 확인 완료(read_at)는 바뀌지 않는다")
    void detailDoesNotChangeReadAt() {
        long caseId = openCase("IN_PROGRESS");
        long unread = guidance(caseId, 1, 1, false);
        long read = guidance(caseId, 2, 2, true);
        String readAtBefore = jdbc.queryForObject("SELECT CAST(read_at AS CHAR) FROM notifications WHERE id = ?",
                String.class, read);

        JsonNode unreadData = data(get(LIST + "/" + unread));
        JsonNode readData = data(get(LIST + "/" + read));
        data(get(LIST + "/" + unread));

        assertThat(unreadData.path("readAt").isNull()).isTrue();
        assertThat(readData.path("readAt").isNull()).isFalse();
        flush();
        assertThat(jdbc.queryForObject("SELECT read_at IS NULL FROM notifications WHERE id = ?", Boolean.class,
                unread)).isTrue();
        assertThat(jdbc.queryForObject("SELECT CAST(read_at AS CHAR) FROM notifications WHERE id = ?", String.class,
                read)).isEqualTo(readAtBefore);
        // 상세를 열어도 목록의 확인 건수는 그대로다.
        assertThat(data(get(LIST)).path("counts").path("read").asInt()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-165 상세는 없는 알림, 다른 기업·퇴사 직원의 안내, 사후관리 안내가 아닌 알림이면 404이고 열람 기록을 남기지 않는다")
    void detailNotFound() {
        HiddenCases hidden = insertHiddenCases();
        long other = guidance(hidden.otherCase(), 1, 1, false);
        long ended = guidance(hidden.endedCase(), 1, 1, false);
        jdbc.update("INSERT INTO notifications (exam_assignment_id, created_by_account_id, notification_type, title, "
                + "body) VALUES (?, ?, 'EXAM_REJECTED', '반려(가짜)', '사유(가짜)')", employee1Assignment, healthAccountId);
        long rejection = lastInsertId();
        int logsBefore = totalAccessLogCount();

        for (long notificationId : new long[] {other, ended, rejection, 999_999_999L}) {
            MvcTestResult result = get(LIST + "/" + notificationId);
            assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(errorCode(result)).isEqualTo("RESOURCE_NOT_FOUND");
        }
        assertThat(totalAccessLogCount()).isEqualTo(logsBefore);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-253 목록과 상세는 다시 열 안내문 번호(draftId)를 준다")
    void listAndDetailGiveDraftId() {
        long notificationId = guidance(openCase("IN_PROGRESS"), 1, 1, false);
        long draftId = jdbc.queryForObject("SELECT follow_up_draft_id FROM notifications WHERE id = ?", Long.class,
                notificationId);

        assertThat(data(get(LIST)).path("items").get(0).path("draftId").longValue()).isEqualTo(draftId);
        assertThat(data(get(LIST + "/" + notificationId)).path("draftId").longValue()).isEqualTo(draftId);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-254 7일 미열람은 건마다 마지막 성공 안내만 보고 끝난 건은 뺀다")
    void unreadOver7DaysUsesLatestSentOfOpenCases() {
        long resent = openCase("IN_PROGRESS");
        guidance(resent, 20, 20, false);                      // 뒤에 다시 보냈으므로 빠진다
        guidance(resent, 1, 1, false);
        long retried = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "IN_PROGRESS");
        long lateRetry = guidance(retried, 15, 8, false);     // 늦게 재시도해 성공한 것이 마지막 안내다
        guidance(retried, 10, 9, false);
        long hrId = employeeId(HR_EMAIL);
        guidance(insertApprovedCase(regularAssignment(hrId), hrId, accountId(HR_EMAIL), "COMPLETED"), 9, 9, false);

        assertThat(ids(data(get(LIST + "?unreadOver7Days=true")))).containsExactly(lateRetry);
        assertThat(data(get("/api/v1/dashboards/health?examYear=" + year)).path("unreadOver7DaysCount").longValue())
                .isEqualTo(1);
    }

    private java.util.List<Long> ids(JsonNode data) {
        java.util.List<Long> ids = new java.util.ArrayList<>();
        data.path("items").forEach(item -> ids.add(item.path("notificationId").longValue()));
        return ids;
    }
}
