package com.teamwell.backend.followup;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 사후관리 관리 완료·지정 취소(API-HEALTH-010) 테스트. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 */
class FollowUpCaseCloseTest extends FollowUpTestBase {

    private static final String URI = "/api/v1/follow-up-cases/";

    @Autowired
    private EntityManager entityManager;

    private MvcTestResult patch(long caseId, String json) {
        return patch(caseId, json, healthToken);
    }

    private MvcTestResult patch(long caseId, String json, String token) {
        return mvc.patch().uri(URI + caseId).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private String errorCode(MvcTestResult result) {
        return body(result).path("error").path("code").asString();
    }

    private long caseWithStatus(String status) {
        return insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, status);
    }

    // 테스트가 하나의 트랜잭션이라 JPA가 바꾼 값은 flush해야 JDBC 조회에 보인다.
    private Map<String, Object> row(long caseId) {
        entityManager.flush();
        return jdbc.queryForMap("SELECT * FROM follow_up_cases WHERE id = ?", caseId);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-132 관리 중인 건을 완료하면 200과 확인 완료 사유·완료 시각·메모가 남는다")
    void completesInProgressCase() {
        long caseId = caseWithStatus("IN_PROGRESS");

        MvcTestResult result = patch(caseId, "{\"status\":\"COMPLETED\",\"closureNote\":\" 확진검사 결과 확인함 \"}");

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = body(result).path("data");
        assertThat(data.path("caseId").longValue()).isEqualTo(caseId);
        assertThat(data.path("status").asString()).isEqualTo("COMPLETED");
        assertThat(data.path("closureReason").asString()).isEqualTo("CONFIRMED");
        assertThat(data.path("completedAt").isTextual()).isTrue();
        assertThat(data.path("canceledAt").isNull()).isTrue();
        var row = row(caseId);
        assertThat(row.get("status")).isEqualTo("COMPLETED");
        assertThat(row.get("closure_reason")).isEqualTo("CONFIRMED");
        assertThat(row.get("closure_note")).isEqualTo("확진검사 결과 확인함");
        assertThat(row.get("completed_at")).isNotNull();
        assertThat(row.get("canceled_at")).isNull();
        assertThat(row.get("canceled_by_account_id")).isNull();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-133 메모를 비우거나 공백만 보내도 완료되고 메모는 비어 있다")
    void completesWithoutNote() {
        long first = caseWithStatus("IN_PROGRESS");
        assertThat(patch(first, "{\"status\":\"COMPLETED\"}")).hasStatus(HttpStatus.OK);
        assertThat(row(first).get("closure_note")).isNull();

        long second = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "IN_PROGRESS");
        assertThat(patch(second, "{\"status\":\"COMPLETED\",\"closureNote\":\"   \"}")).hasStatus(HttpStatus.OK);
        assertThat(row(second).get("closure_note")).isNull();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-134 안내 전 건을 취소하면 건은 남고 취소한 사람·시각·메모가 기록된다")
    void cancelsPendingCaseKeepingRecord() {
        long caseId = caseWithStatus("PENDING");

        MvcTestResult result = patch(caseId, "{\"status\":\"CANCELED\",\"closureNote\":\"잘못 지정함\"}");

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = body(result).path("data");
        assertThat(data.path("status").asString()).isEqualTo("CANCELED");
        assertThat(data.path("closureReason").isNull()).isTrue();
        assertThat(data.path("completedAt").isNull()).isTrue();
        assertThat(data.path("canceledAt").isTextual()).isTrue();
        var row = row(caseId);
        assertThat(row.get("status")).isEqualTo("CANCELED");
        assertThat(((Number) row.get("canceled_by_account_id")).longValue()).isEqualTo(healthAccountId);
        assertThat(row.get("canceled_at")).isNotNull();
        assertThat(row.get("closure_note")).isEqualTo("잘못 지정함");
        assertThat(row.get("closure_reason")).isNull();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-135 취소한 뒤에는 같은 검진 건을 다시 지정할 수 있다")
    void canDesignateAgainAfterCancel() {
        long submission = insertApprovedSubmission(employee1Assignment, employee1AccountId,
                "2026-12-01 01:00:00", "GENERAL_DISEASE_SUSPECTED");
        long caseId = insertCase(employee1Assignment, submission, employee1Id, "PENDING");

        assertThat(patch(caseId, "{\"status\":\"CANCELED\"}")).hasStatus(HttpStatus.OK);
        MvcTestResult again = post("/api/v1/follow-up-cases",
                "{\"submissionId\": %d, \"designationReason\": \"다시 지정(가짜)\"}".formatted(submission));

        assertThat(again).hasStatus(HttpStatus.CREATED);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-136 관리 중이 아닌 건(안내 전)을 완료하면 409 INVALID_STATE이고 상태는 그대로다")
    void completingPendingCaseIsConflict() {
        long caseId = caseWithStatus("PENDING");

        MvcTestResult result = patch(caseId, "{\"status\":\"COMPLETED\"}");

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        assertThat(errorCode(result)).isEqualTo("INVALID_STATE");
        assertThat(row(caseId).get("status")).isEqualTo("PENDING");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-137 안내를 보낸 뒤(관리 중)에는 지정을 취소할 수 없다 409 INVALID_STATE")
    void cancelingInProgressCaseIsConflict() {
        long caseId = caseWithStatus("IN_PROGRESS");

        MvcTestResult result = patch(caseId, "{\"status\":\"CANCELED\"}");

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        assertThat(errorCode(result)).isEqualTo("INVALID_STATE");
        assertThat(row(caseId).get("status")).isEqualTo("IN_PROGRESS");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-138 이미 완료·취소된 건은 다시 바꿀 수 없다 409 INVALID_STATE")
    void closedCaseCannotBeChanged() {
        long completed = caseWithStatus("COMPLETED");
        long canceled = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "CANCELED");

        for (long caseId : new long[] {completed, canceled}) {
            for (String status : new String[] {"COMPLETED", "CANCELED"}) {
                MvcTestResult result = patch(caseId, "{\"status\":\"%s\"}".formatted(status));
                assertThat(result).hasStatus(HttpStatus.CONFLICT);
                assertThat(errorCode(result)).isEqualTo("INVALID_STATE");
            }
        }
        assertThat(row(completed).get("status")).isEqualTo("COMPLETED");
        assertThat(row(canceled).get("status")).isEqualTo("CANCELED");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-139 상태가 비었거나 완료·취소가 아니면 400 VALIDATION_FAILED(퇴사 종료도 못 만든다)")
    void rejectsOtherStatuses() {
        long caseId = caseWithStatus("IN_PROGRESS");

        for (String json : new String[] {"{}", "{\"status\":\"\"}", "{\"status\":\"IN_PROGRESS\"}",
                "{\"status\":\"PENDING\"}", "{\"status\":\"RESIGNED\"}", "{\"status\":\"completed\"}"}) {
            MvcTestResult result = patch(caseId, json);
            assertThat(result).as(json).hasStatus(HttpStatus.BAD_REQUEST);
            assertThat(errorCode(result)).as(json).isEqualTo("VALIDATION_FAILED");
        }
        assertThat(row(caseId).get("status")).isEqualTo("IN_PROGRESS");

        // 본문이 없거나 JSON이 깨져도 400이다.
        MvcTestResult noBody = mvc.patch().uri(URI + caseId).header(HttpHeaders.AUTHORIZATION, "Bearer " + healthToken)
                .contentType(MediaType.APPLICATION_JSON).exchange();
        assertThat(noBody).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(patch(caseId, "{\"status\":")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-140 메모는 500자까지 받고 501자부터는 400 VALIDATION_FAILED다")
    void noteLengthLimit() {
        long caseId = caseWithStatus("IN_PROGRESS");

        MvcTestResult tooLong = patch(caseId, "{\"status\":\"COMPLETED\",\"closureNote\":\"%s\"}".formatted("가".repeat(501)));
        assertThat(tooLong).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(errorCode(tooLong)).isEqualTo("VALIDATION_FAILED");
        assertThat(row(caseId).get("status")).isEqualTo("IN_PROGRESS");

        assertThat(patch(caseId, "{\"status\":\"COMPLETED\",\"closureNote\":\"%s\"}".formatted("가".repeat(500))))
                .hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-141 없는 건·다른 기업의 건·퇴사한 직원의 건은 모두 404 RESOURCE_NOT_FOUND다")
    void unreachableCasesAreNotFound() {
        long otherAssignment = insertOtherCompanyAssignment();
        long otherEmployee = jdbc.queryForObject("SELECT employee_id FROM exam_assignments WHERE id = ?", Long.class,
                otherAssignment);
        long otherCase = insertApprovedCase(otherAssignment, otherEmployee, employee1AccountId, "IN_PROGRESS");
        long endedCase = caseWithStatus("IN_PROGRESS");
        endEmployee(employee1Id);

        for (long caseId : new long[] {otherCase, endedCase, 999_999_999L}) {
            MvcTestResult result = patch(caseId, "{\"status\":\"COMPLETED\"}");
            assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(errorCode(result)).isEqualTo("RESOURCE_NOT_FOUND");
        }
        assertThat(row(otherCase).get("status")).isEqualTo("IN_PROGRESS");
        assertThat(row(endedCase).get("status")).isEqualTo("IN_PROGRESS");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-142 보건 담당자가 아닌 계정과 로그인 없는 요청은 막힌다")
    void onlyHealthManagerCanClose() {
        long caseId = caseWithStatus("IN_PROGRESS");

        MvcTestResult employee = patch(caseId, "{\"status\":\"COMPLETED\"}", login(EMPLOYEE2_EMAIL));
        assertThat(employee).hasStatus(HttpStatus.FORBIDDEN);
        MvcTestResult hr = patch(caseId, "{\"status\":\"COMPLETED\"}", login(HR_EMAIL));
        assertThat(hr).hasStatus(HttpStatus.FORBIDDEN);
        MvcTestResult anonymous = mvc.patch().uri(URI + caseId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"COMPLETED\"}").exchange();
        assertThat(anonymous).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(row(caseId).get("status")).isEqualTo("IN_PROGRESS");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-143 완료·취소는 건강정보 열람 기록을 남기지 않는다")
    void doesNotWriteAccessLog() {
        long completed = caseWithStatus("IN_PROGRESS");
        long pending = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "PENDING");
        int before = totalAccessLogCount();

        assertThat(patch(completed, "{\"status\":\"COMPLETED\"}")).hasStatus(HttpStatus.OK);
        assertThat(patch(pending, "{\"status\":\"CANCELED\"}")).hasStatus(HttpStatus.OK);

        assertThat(totalAccessLogCount()).isEqualTo(before);
    }
}
