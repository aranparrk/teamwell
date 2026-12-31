package com.teamwell.backend.followupconsultation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.teamwell.backend.followupdraft.DraftTestBase;
import tools.jackson.databind.JsonNode;

/**
 * 상담 일정 등록·완료·취소(API-HEALTH-020, 021) 테스트. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 * 동시에 두 번 처리하는 경우는 커밋되는 데이터가 필요해서 따로 둔다.
 */
class ConsultationTest extends DraftTestBase {

    private static final ZoneOffset KOREA = ZoneOffset.ofHours(9);
    private static final String LOCATION = "본관 건강관리실(가짜)";
    private static final String FUTURE = "2099-01-05T05:00:00Z";

    private MvcTestResult register(long caseId, String scheduledAt, String location) {
        return post("/api/v1/follow-up-cases/" + caseId + "/consultations",
                objectMapper.writeValueAsString(Map.of("scheduledAt", scheduledAt, "location", location)));
    }

    private MvcTestResult change(long consultationId, String json) {
        return patch("/api/v1/follow-up-consultations/" + consultationId, json);
    }

    private long registered(long caseId) {
        MvcTestResult result = register(caseId, FUTURE, LOCATION);
        assertThat(result).hasStatus(HttpStatus.CREATED);
        return body(result).path("data").path("consultationId").longValue();
    }

    private Map<String, Object> row(long consultationId) {
        flush();
        return jdbc.queryForMap("SELECT * FROM follow_up_consultations WHERE id = ?", consultationId);
    }

    private int consultationCount(long caseId) {
        flush();
        return jdbc.queryForObject("SELECT COUNT(*) FROM follow_up_consultations WHERE follow_up_case_id = ?",
                Integer.class, caseId);
    }

    // 지금 시각에서 hours만큼 옮긴 시각을 한국 시간 표기(+09:00)로 만든다.
    private static String koreaTimeFromNow(int hours) {
        // toString()은 초가 00이면 초를 빼고 적어 서버가 읽지 못하므로, 초까지 적는 형식을 쓴다.
        return OffsetDateTime.now(KOREA).plusHours(hours).truncatedTo(ChronoUnit.SECONDS)
                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-170 관리 중 건에 등록하면 201, 상담을 저장하고 상담 알림 1건을 SENT로 남긴다")
    void registerSucceeds() {
        long caseId = openCase("IN_PROGRESS");

        MvcTestResult result = register(caseId, FUTURE, "  " + LOCATION + "  ");

        assertThat(result).hasStatus(HttpStatus.CREATED);
        JsonNode data = body(result).path("data");
        assertThat(data.path("caseId").longValue()).isEqualTo(caseId);
        assertThat(data.path("scheduledAt").asString()).isEqualTo(FUTURE);
        assertThat(data.path("location").asString()).isEqualTo(LOCATION);
        assertThat(data.path("deliveryStatus").asString()).isEqualTo("SENT");
        Map<String, Object> saved = row(data.path("consultationId").longValue());
        assertThat(saved.get("scheduled_at")).isEqualTo(LocalDateTime.of(2099, 1, 5, 5, 0));
        assertThat(((Number) saved.get("created_by_account_id")).longValue()).isEqualTo(healthAccountId);
        Map<String, Object> notification = jdbc.queryForMap("SELECT * FROM notifications WHERE id = ?",
                data.path("notificationId").longValue());
        assertThat(notification.get("notification_type")).isEqualTo("CONSULTATION_SCHEDULE");
        assertThat(((Number) notification.get("follow_up_case_id")).longValue()).isEqualTo(caseId);
        assertThat(fakeDispatcher.calls).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-171 알림에 적는 상담 날짜·시간은 한국 시간이고 UTC로는 전날이어도 한국 날짜로 적는다")
    void notificationUsesKoreanTime() {
        long caseId = openCase("IN_PROGRESS");

        MvcTestResult result = register(caseId, "2099-01-04T15:30:00Z", LOCATION);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        flush();
        String body = jdbc.queryForObject("SELECT body FROM notifications WHERE id = ?", String.class,
                body(result).path("data").path("notificationId").longValue());
        assertThat(body).contains("2099년 1월 5일 (월) 00:30", LOCATION);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-172 한국 시간으로 지난 시각은 400이고 저장하지 않는다")
    void pastKoreanTimeIsRejected() {
        long caseId = openCase("IN_PROGRESS");

        // 시간대를 무시하고 UTC로 읽으면 8시간 뒤로 보이는 값이라, 시간대를 반영해야만 막힌다.
        MvcTestResult result = register(caseId, koreaTimeFromNow(-1), LOCATION);

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(errorCode(result)).isEqualTo("VALIDATION_FAILED");
        assertThat(consultationCount(caseId)).isZero();
        assertThat(fakeDispatcher.calls).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-173 한국 시간으로 앞으로의 시각은 등록되고 같은 순간의 UTC로 저장한다")
    void futureKoreanTimeIsAccepted() {
        long caseId = openCase("IN_PROGRESS");
        String scheduledAt = koreaTimeFromNow(1);

        MvcTestResult result = register(caseId, scheduledAt, LOCATION);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(body(result).path("data").path("scheduledAt").asString())
                .isEqualTo(OffsetDateTime.parse(scheduledAt).toInstant().toString());
    }

    @Test
    @DisplayName("UT-BE-HEALTH-174 시각·장소가 없거나 장소가 200자를 넘거나 시간대 없는 시각이면 400이다")
    void invalidInputIsRejected() {
        long caseId = openCase("IN_PROGRESS");
        String uri = "/api/v1/follow-up-cases/" + caseId + "/consultations";

        for (MvcTestResult result : new MvcTestResult[] {
                post(uri, "{\"location\":\"" + LOCATION + "\"}"),
                post(uri, "{\"scheduledAt\":\"" + FUTURE + "\"}"),
                register(caseId, FUTURE, "   "),
                register(caseId, FUTURE, "가".repeat(201)),
                register(caseId, "2099-01-05T14:00:00", LOCATION)}) {
            assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        }
        assertThat(consultationCount(caseId)).isZero();
        assertThat(register(caseId, FUTURE, "가".repeat(200))).hasStatus(HttpStatus.CREATED);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-175 안내 전·관리 완료·취소된 건에는 등록할 수 없다(409)")
    void onlyInProgressCaseAcceptsConsultation() {
        long caseId = openCase("PENDING");

        for (String status : new String[] {"PENDING", "COMPLETED", "CANCELED"}) {
            if (!"PENDING".equals(status)) {
                String extra = "COMPLETED".equals(status)
                        ? "completed_at = NOW(), closure_reason = 'CONFIRMED', canceled_at = NULL"
                        : "completed_at = NULL, closure_reason = NULL, canceled_at = NOW(), "
                                + "canceled_by_account_id = " + healthAccountId;
                jdbc.update("UPDATE follow_up_cases SET status = ?, " + extra + " WHERE id = ?", status, caseId);
            }
            MvcTestResult result = register(caseId, FUTURE, LOCATION);
            assertThat(result).hasStatus(HttpStatus.CONFLICT);
            assertThat(errorCode(result)).isEqualTo("INVALID_STATE");
        }
        assertThat(consultationCount(caseId)).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-176 다른 보건 담당자가 있으면 본인 건은 등록·완료·취소할 수 없다(403)")
    void ownCaseIsForbidden() {
        insertSecondHealthManager(companyId(), "second-health@teamwell.test");
        long caseId = insertApprovedCase(healthAssignment, healthEmployeeId, healthAccountId, "IN_PROGRESS");
        jdbc.update("INSERT INTO follow_up_consultations (follow_up_case_id, scheduled_at, location, "
                + "created_by_account_id) VALUES (?, '2099-01-05 05:00:00', ?, ?)", caseId, LOCATION,
                healthAccountId);
        long consultationId = lastInsertId();

        assertThat(register(caseId, FUTURE, LOCATION)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(change(consultationId, "{\"status\":\"CANCELED\"}")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(row(consultationId).get("canceled_at")).isNull();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-177 없는 건·다른 기업·퇴사 직원의 건과 상담은 404다")
    void invisibleTargetsAreNotFound() {
        long caseId = openCase("IN_PROGRESS");
        long consultationId = registered(caseId);
        assertThat(register(999_999L, FUTURE, LOCATION)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(change(999_999L, "{\"status\":\"CANCELED\"}")).hasStatus(HttpStatus.NOT_FOUND);

        long otherAssignment = insertOtherCompanyAssignment();
        long otherEmployee = jdbc.queryForObject("SELECT employee_id FROM exam_assignments WHERE id = ?", Long.class,
                otherAssignment);
        long otherCase = insertApprovedCase(otherAssignment, otherEmployee, employee2AccountId, "IN_PROGRESS");
        assertThat(register(otherCase, FUTURE, LOCATION)).hasStatus(HttpStatus.NOT_FOUND);

        flush();
        endEmployee(employee1Id);
        assertThat(register(caseId, FUTURE, LOCATION)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(change(consultationId, "{\"status\":\"CANCELED\"}")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-178 알림 발송이 실패해도 상담 일정은 남고 알림은 FAILED로 기록한다")
    void deliveryFailureKeepsConsultation() {
        long caseId = openCase("IN_PROGRESS");
        fakeDispatcher.fail = true;

        MvcTestResult result = register(caseId, FUTURE, LOCATION);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(body(result).path("data").path("deliveryStatus").asString()).isEqualTo("FAILED");
        assertThat(consultationCount(caseId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT delivery_status FROM notification_deliveries WHERE notification_id = ?",
                String.class, body(result).path("data").path("notificationId").longValue())).isEqualTo("FAILED");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-179 완료하면 메모와 누가 언제 했는지 기록하고 상세에 메모가 보인다")
    void completeRecordsWhoWhenAndMemo() {
        long caseId = openCase("IN_PROGRESS");
        long consultationId = registered(caseId);

        MvcTestResult result = change(consultationId, "{\"status\":\"COMPLETED\",\"memo\":\"  확인함(가짜)  \"}");

        assertThat(result).hasStatusOk();
        JsonNode data = body(result).path("data");
        assertThat(data.path("status").asString()).isEqualTo("COMPLETED");
        assertThat(data.path("memo").asString()).isEqualTo("확인함(가짜)");
        assertThat(data.path("completedAt").isNull()).isFalse();
        Map<String, Object> saved = row(consultationId);
        assertThat(((Number) saved.get("completed_by_account_id")).longValue()).isEqualTo(healthAccountId);
        assertThat(saved.get("completed_at")).isNotNull();
        assertThat(saved.get("completion_note")).isEqualTo("확인함(가짜)");
        JsonNode detail = body(get("/api/v1/follow-up-cases/" + caseId)).path("data").path("consultations").path(0);
        assertThat(detail.path("memo").asString()).isEqualTo("확인함(가짜)");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-180 완료인데 메모가 없거나 501자거나 상태 값이 틀리면 400이고 500자는 된다")
    void completeValidatesMemo() {
        long consultationId = registered(openCase("IN_PROGRESS"));

        for (String json : new String[] {
                "{\"status\":\"COMPLETED\"}",
                "{\"status\":\"COMPLETED\",\"memo\":\"   \"}",
                "{\"status\":\"COMPLETED\",\"memo\":\"" + "가".repeat(501) + "\"}",
                "{\"status\":\"DONE\",\"memo\":\"가\"}",
                "{}"}) {
            assertThat(change(consultationId, json)).hasStatus(HttpStatus.BAD_REQUEST);
        }
        assertThat(row(consultationId).get("completed_at")).isNull();
        assertThat(change(consultationId, "{\"status\":\"COMPLETED\",\"memo\":\"" + "가".repeat(500) + "\"}"))
                .hasStatusOk();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-181 취소하면 취소 시각을 기록하고 메모는 저장하지 않으며 다시 등록할 수 있다")
    void cancelAndRegisterAgain() {
        long caseId = openCase("IN_PROGRESS");
        long consultationId = registered(caseId);

        MvcTestResult result = change(consultationId, "{\"status\":\"CANCELED\",\"memo\":\"무시(가짜)\"}");

        assertThat(result).hasStatusOk();
        assertThat(body(result).path("data").path("canceledAt").isNull()).isFalse();
        assertThat(row(consultationId).get("completion_note")).isNull();
        assertThat(register(caseId, FUTURE, LOCATION)).hasStatus(HttpStatus.CREATED);
        assertThat(consultationCount(caseId)).isEqualTo(2);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-182 이미 완료·취소된 상담은 바꿀 수 없다(409)")
    void closedConsultationCannotChange() {
        long caseId = openCase("IN_PROGRESS");
        long completed = registered(caseId);
        long canceled = registered(caseId);
        assertThat(change(completed, "{\"status\":\"COMPLETED\",\"memo\":\"처음(가짜)\"}")).hasStatusOk();
        assertThat(change(canceled, "{\"status\":\"CANCELED\"}")).hasStatusOk();

        for (long consultationId : new long[] {completed, canceled}) {
            for (String json : new String[] {"{\"status\":\"COMPLETED\",\"memo\":\"다시(가짜)\"}",
                    "{\"status\":\"CANCELED\"}"}) {
                MvcTestResult result = change(consultationId, json);
                assertThat(result).hasStatus(HttpStatus.CONFLICT);
                assertThat(errorCode(result)).isEqualTo("INVALID_STATE");
            }
        }
        assertThat(row(completed).get("completion_note")).isEqualTo("처음(가짜)");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-183 보건 담당자가 아니면 403, 로그인하지 않으면 401이다")
    void otherRolesAreRejected() {
        long consultationId = registered(openCase("IN_PROGRESS"));
        String uri = "/api/v1/follow-up-consultations/" + consultationId;

        for (String email : new String[] {EMPLOYEE1_EMAIL, HR_EMAIL, OPERATOR_EMAIL}) {
            assertThat(mvc.patch().uri(uri).header("Authorization", "Bearer " + login(email))
                    .contentType("application/json").content("{\"status\":\"CANCELED\"}").exchange())
                    .hasStatus(HttpStatus.FORBIDDEN);
        }
        assertThat(mvc.patch().uri(uri).contentType("application/json").content("{\"status\":\"CANCELED\"}")
                .exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(row(consultationId).get("canceled_at")).isNull();
    }
}
