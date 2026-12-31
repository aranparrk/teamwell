package com.teamwell.backend.notification;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.teamwell.backend.followup.FollowUpTestBase;
import tools.jackson.databind.JsonNode;

/**
 * 내 알림 목록(API-COMMON-001)과 읽음 처리(API-COMMON-002) 테스트. MySQL이 필요하다.
 * 모든 값은 명백한 가짜다(COM-08).
 */
class MyNotificationTest extends FollowUpTestBase {

    private static final String URL = "/api/v1/notifications";
    private static final String READ_TRUE = "{\"read\":true}";

    @Autowired
    private EntityManager entityManager;

    private String employeeToken;
    private long employee1Case;

    @BeforeEach
    void setUp() {
        employeeToken = login(EMPLOYEE1_EMAIL);
        employee1Case = insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, "IN_PROGRESS");
    }

    @Test
    @DisplayName("UT-BE-COMMON-026 검진 알림과 사후관리 알림을 최신순으로 함께 준다")
    void listsBothKinds() {
        long guidance = insertGuidance(employee1Case, null, 2, true);
        long rejected = insertExamNotification(employee1Assignment, "SENT", 1);

        JsonNode data = data(get(URL, employeeToken));

        assertThat(data.path("totalCount").asInt()).isEqualTo(2);
        JsonNode first = data.path("items").get(0);
        assertThat(first.path("notificationId").asLong()).isEqualTo(rejected);
        assertThat(first.path("type").asString()).isEqualTo("EXAM_REJECTED");
        assertThat(first.path("title").asString()).isEqualTo("반려(가짜)");
        assertThat(first.path("body").asString()).isEqualTo("사유(가짜)");
        assertThat(first.path("sentAt").asString()).endsWith("Z");
        assertThat(first.path("readAt").isNull()).isTrue();
        assertThat(first.path("examAssignmentId").asLong()).isEqualTo(employee1Assignment);
        assertThat(first.path("followUpCaseId").isNull()).isTrue();
        JsonNode second = data.path("items").get(1);
        assertThat(second.path("notificationId").asLong()).isEqualTo(guidance);
        assertThat(second.path("readAt").isNull()).isFalse();
        assertThat(second.path("examAssignmentId").isNull()).isTrue();
        assertThat(second.path("followUpCaseId").asLong()).isEqualTo(employee1Case);
    }

    @Test
    @DisplayName("UT-BE-COMMON-027 발송 실패만 있는 알림과 다른 직원의 알림은 목록에 없고 읽음 처리는 404다")
    void hidesUnsentAndOthers() {
        long failed = insertExamNotification(employee1Assignment, "FAILED", 1);
        long others = insertExamNotification(employee2Assignment, "SENT", 1);

        assertThat(data(get(URL, employeeToken)).path("items")).isEmpty();
        for (long id : new long[] {failed, others, 999_999_999L}) {
            assertError(read(id, READ_TRUE, employeeToken), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE id IN (?, ?) "
                + "AND read_at IS NOT NULL", Integer.class, failed, others)).isZero();
    }

    @Test
    @DisplayName("UT-BE-COMMON-028 안 읽은 알림만 고르고 쪽을 나누며 범위를 벗어난 쪽 크기는 400이다")
    void filtersUnreadAndPages() {
        insertGuidance(employee1Case, null, 3, true);
        long older = insertExamNotification(employee1Assignment, "SENT", 2);
        insertExamNotification(employee1Assignment, "SENT", 1);

        JsonNode data = data(get(URL + "?unreadOnly=true&page=1&size=1", employeeToken));

        assertThat(data.path("totalCount").asInt()).isEqualTo(2);
        assertThat(data.path("totalPages").asInt()).isEqualTo(2);
        assertThat(data.path("items")).hasSize(1);
        assertThat(data.path("items").get(0).path("notificationId").asLong()).isEqualTo(older);
        assertError(get(URL + "?size=101", employeeToken), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertError(get(URL + "?page=-1", employeeToken), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
    }

    @Test
    @DisplayName("UT-BE-COMMON-029 처음 읽으면 시각을 기록하고 안 읽은 목록에서 빠진다")
    void recordsFirstRead() {
        long id = insertExamNotification(employee1Assignment, "SENT", 1);

        JsonNode data = data(read(id, READ_TRUE, employeeToken));

        assertThat(data.path("notificationId").asLong()).isEqualTo(id);
        assertThat(data.path("readAt").asString()).endsWith("Z");
        JsonNode listed = data(get(URL, employeeToken)).path("items").get(0);
        assertThat(listed.path("readAt").asString()).isEqualTo(data.path("readAt").asString());
        assertThat(data(get(URL + "?unreadOnly=true", employeeToken)).path("totalCount").asInt()).isZero();
    }

    @Test
    @DisplayName("UT-BE-COMMON-030 다시 읽어도 처음 읽은 시각이 바뀌지 않는다")
    void keepsFirstReadTime() {
        long id = insertExamNotification(employee1Assignment, "SENT", 1);
        jdbc.update("UPDATE notifications SET read_at = '2026-12-02 03:04:05' WHERE id = ?", id);

        assertThat(data(read(id, READ_TRUE, employeeToken)).path("readAt").asString())
                .isEqualTo("2026-12-02T03:04:05Z");
    }

    @Test
    @DisplayName("UT-BE-COMMON-031 읽음 값이 true가 아니면 400이고 읽음 처리하지 않는다")
    void acceptsOnlyTrue() {
        long id = insertExamNotification(employee1Assignment, "SENT", 1);

        assertError(read(id, "{\"read\":false}", employeeToken), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertError(read(id, "{}", employeeToken), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertThat(data(get(URL + "?unreadOnly=true", employeeToken)).path("totalCount").asInt()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-COMMON-032 보건 담당자도 본인 알림을 받고 운영자는 빈 목록을 받는다")
    void worksForEveryRole() {
        long id = insertExamNotification(healthAssignment, "SENT", 1);

        JsonNode data = data(get(URL, healthToken));
        assertThat(data.path("totalCount").asInt()).isEqualTo(1);
        assertThat(data.path("items").get(0).path("notificationId").asLong()).isEqualTo(id);

        String operatorToken = login(OPERATOR_EMAIL);
        assertThat(data(get(URL, operatorToken)).path("items")).isEmpty();
        assertError(read(id, READ_TRUE, operatorToken), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
    }

    @Test
    @DisplayName("UT-BE-COMMON-033 로그인 안 하면 401, 소속이 끝나면 403이다")
    void requiresLoginAndAffiliation() {
        assertError(mvc.get().uri(URL).exchange(), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");

        // 앞 요청이 읽어 둔 직원 정보가 남아 있으면 바뀐 소속이 보이지 않으므로 비우고 다시 읽게 한다.
        endEmployee(employee1Id);
        entityManager.clear();
        assertError(get(URL, employeeToken), HttpStatus.FORBIDDEN, "FORBIDDEN");
    }

    @Test
    @DisplayName("UT-BE-COMMON-040 보낸 담당자의 이름과 부서를 주고 자동으로 보낸 알림은 둘 다 null이다")
    void showsSender() {
        jdbc.update("UPDATE employees SET name = '가짜담당자', department = '가짜부서' "
                + "WHERE id = (SELECT employee_id FROM accounts WHERE id = ?)", healthAccountId);
        long automatic = insertExamNotification(employee1Assignment, "SENT", 2);
        jdbc.update("UPDATE notifications SET created_by_account_id = NULL WHERE id = ?", automatic);
        insertExamNotification(employee1Assignment, "SENT", 1);

        JsonNode items = data(get(URL, employeeToken)).path("items");

        assertThat(items.get(0).path("senderName").asString()).isEqualTo("가짜담당자");
        assertThat(items.get(0).path("senderDepartment").asString()).isEqualTo("가짜부서");
        assertThat(items.get(1).path("senderName").isNull()).isTrue();
        assertThat(items.get(1).path("senderDepartment").isNull()).isTrue();
    }

    /** 결과지 반려 알림 한 건과 발송 기록 한 줄. */
    private long insertExamNotification(long assignmentId, String deliveryStatus, int sentDaysAgo) {
        jdbc.update("INSERT INTO notifications (exam_assignment_id, created_by_account_id, notification_type, "
                + "title, body) VALUES (?, ?, 'EXAM_REJECTED', '반려(가짜)', '사유(가짜)')", assignmentId, healthAccountId);
        long notificationId = lastInsertId();
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status, attempted_at) "
                + "VALUES (?, ?, UTC_TIMESTAMP() - INTERVAL ? DAY)", notificationId, deliveryStatus, sentDaysAgo);
        return notificationId;
    }

    private MvcTestResult read(long notificationId, String json, String token) {
        return mvc.patch().uri(URL + "/" + notificationId).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private JsonNode data(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.OK);
        return body(result).path("data");
    }

    private void assertError(MvcTestResult result, HttpStatus expected, String code) {
        assertThat(result).hasStatus(expected);
        assertThat(body(result).path("error").path("code").asString()).isEqualTo(code);
    }
}
