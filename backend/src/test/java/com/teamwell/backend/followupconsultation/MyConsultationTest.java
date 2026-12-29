package com.teamwell.backend.followupconsultation;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamwell.backend.followup.FollowUpTestBase;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 임직원 본인의 상담 일정 목록(API-EMP-014) 테스트. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 */
class MyConsultationTest extends FollowUpTestBase {

    private static final String LIST = "/api/v1/employees/me/consultations";
    private static final String MEMO = "완료 메모(가짜)";

    @Autowired
    private EntityManager entityManager;

    private String employeeToken;
    private long caseId;

    @BeforeEach
    void prepareCase() {
        employeeToken = login(EMPLOYEE1_EMAIL);
        caseId = insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, "IN_PROGRESS");
    }

    @Test
    @DisplayName("UT-BE-EMP-075 본인 상담만 늦은 시각순으로 주고 예정·완료·취소 상태를 계산하며 완료 메모는 주지 않는다")
    void listsWithStatus() {
        long scheduled = insertConsultation(caseId, "2027-01-20 05:00:00", "SCHEDULED");
        long completed = insertConsultation(caseId, "2027-01-10 05:00:00", "COMPLETED");
        long canceled = insertConsultation(caseId, "2027-01-15 05:00:00", "CANCELED");
        long othersCase = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "IN_PROGRESS");
        insertConsultation(othersCase, "2027-01-25 05:00:00", "SCHEDULED");

        JsonNode data = data(get(LIST, employeeToken));

        assertThat(data.path("totalCount").asInt()).isEqualTo(3);
        assertItem(data.path("items").get(0), scheduled, "SCHEDULED");
        assertItem(data.path("items").get(1), canceled, "CANCELED");
        assertItem(data.path("items").get(2), completed, "COMPLETED");
        JsonNode first = data.path("items").get(0);
        assertThat(first.path("caseId").asLong()).isEqualTo(caseId);
        assertThat(first.path("scheduledAt").asString()).isEqualTo("2027-01-20T05:00:00Z");
        assertThat(first.path("location").asString()).isEqualTo("보건실(가짜)");
        assertThat(data.toString()).doesNotContain(MEMO);
    }

    @Test
    @DisplayName("UT-BE-EMP-076 상담이 없으면 빈 목록을 준다")
    void givesEmptyList() {
        JsonNode data = data(get(LIST, employeeToken));

        assertThat(data.path("items").isArray()).isTrue();
        assertThat(data.path("items")).isEmpty();
        assertThat(data.path("totalCount").asInt()).isZero();
        assertThat(data.path("totalPages").asInt()).isZero();
    }

    @Test
    @DisplayName("UT-BE-EMP-077 없는 상태 값, 잘못된 쪽 범위·정렬은 400으로 거절한다")
    void rejectsInvalidCondition() {
        for (String query : new String[] {"?status=UNKNOWN", "?page=-1", "?size=0", "?size=101", "?sort=location"}) {
            assertError(get(LIST + query, employeeToken), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        }
    }

    @Test
    @DisplayName("UT-BE-EMP-082 상태로 거르고 정렬과 쪽 나누기를 지킨다")
    void filtersAndPages() {
        long later = insertConsultation(caseId, "2027-01-20 05:00:00", "SCHEDULED");
        long earlier = insertConsultation(caseId, "2027-01-10 05:00:00", "SCHEDULED");
        long completed = insertConsultation(caseId, "2027-01-05 05:00:00", "COMPLETED");
        long canceled = insertConsultation(caseId, "2027-01-06 05:00:00", "CANCELED");

        JsonNode firstPage = data(get(LIST + "?status=SCHEDULED&sort=scheduledAt,asc&size=1", employeeToken));
        assertThat(firstPage.path("totalCount").asInt()).isEqualTo(2);
        assertThat(firstPage.path("totalPages").asInt()).isEqualTo(2);
        assertItem(firstPage.path("items").get(0), earlier, "SCHEDULED");
        JsonNode secondPage = data(get(LIST + "?status=SCHEDULED&sort=scheduledAt,asc&size=1&page=1", employeeToken));
        assertItem(secondPage.path("items").get(0), later, "SCHEDULED");

        JsonNode completedOnly = data(get(LIST + "?status=COMPLETED", employeeToken));
        assertThat(completedOnly.path("totalCount").asInt()).isEqualTo(1);
        assertItem(completedOnly.path("items").get(0), completed, "COMPLETED");
        JsonNode canceledOnly = data(get(LIST + "?status=CANCELED", employeeToken));
        assertThat(canceledOnly.path("totalCount").asInt()).isEqualTo(1);
        assertItem(canceledOnly.path("items").get(0), canceled, "CANCELED");
    }

    @Test
    @DisplayName("UT-BE-EMP-083 보건 담당자도 직원으로서 본인 상담만 본다")
    void healthManagerSeesOwnOnly() {
        insertConsultation(caseId, "2027-01-20 05:00:00", "SCHEDULED");
        long ownCase = insertApprovedCase(healthAssignment, healthEmployeeId, healthAccountId, "IN_PROGRESS");
        long own = insertConsultation(ownCase, "2027-01-21 05:00:00", "SCHEDULED");

        JsonNode data = data(get(LIST, healthToken));

        assertThat(data.path("totalCount").asInt()).isEqualTo(1);
        assertItem(data.path("items").get(0), own, "SCHEDULED");
    }

    @Test
    @DisplayName("UT-BE-EMP-084 로그인 안 하면 401, 소속이 없거나 끝나면 403")
    void requiresAffiliation() {
        assertError(mvc.get().uri(LIST).exchange(), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertError(get(LIST, login(OPERATOR_EMAIL)), HttpStatus.FORBIDDEN, "FORBIDDEN");

        // 앞 요청이 읽어 둔 직원 정보가 남아 있으면 바뀐 소속이 보이지 않으므로 비우고 다시 읽게 한다.
        endEmployee(employee1Id);
        entityManager.clear();
        assertError(get(LIST, employeeToken), HttpStatus.FORBIDDEN, "FORBIDDEN");
    }

    private long insertConsultation(long followUpCaseId, String scheduledAt, String status) {
        boolean completed = "COMPLETED".equals(status);
        jdbc.update("INSERT INTO follow_up_consultations (follow_up_case_id, scheduled_at, location, "
                + "created_by_account_id, completed_by_account_id, completed_at, completion_note, canceled_at) "
                + "VALUES (?, ?, '보건실(가짜)', ?, ?, ?, ?, ?)", followUpCaseId, scheduledAt, healthAccountId,
                completed ? healthAccountId : null, completed ? scheduledAt : null, completed ? MEMO : null,
                "CANCELED".equals(status) ? scheduledAt : null);
        return lastInsertId();
    }

    private void assertItem(JsonNode item, long consultationId, String status) {
        assertThat(item.path("consultationId").asLong()).isEqualTo(consultationId);
        assertThat(item.path("status").asString()).isEqualTo(status);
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
