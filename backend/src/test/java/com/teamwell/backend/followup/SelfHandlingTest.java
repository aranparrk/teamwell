package com.teamwell.backend.followup;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

import com.teamwell.backend.followupdraft.DraftTestBase;

/**
 * 보건 담당자 본인 건 처리 규칙(이슈 #203). 같은 기업에 일할 수 있는 다른 보건 담당자가 없으면 본인 건을 처리할 수 있고,
 * 있으면 막는다. MySQL이 필요하다. 모든 값은 명백한 가짜다(COM-08).
 */
class SelfHandlingTest extends DraftTestBase {

    private static final String COLLEAGUE_EMAIL = "second-health@teamwell.test";

    @BeforeEach
    void leaveOnlyOneHealthManager() {
        // 개발 DB에 보건 담당자가 더 있어도 "혼자"에서 시작한다. 트랜잭션이 되돌려지면 원래대로다.
        jdbc.update("UPDATE accounts SET role = 'EMPLOYEE' WHERE role = 'HEALTH_MANAGER' AND id <> ?",
                healthAccountId);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-230 혼자면 본인 결과지를 승인·승인 취소·반려할 수 있고 이력에 본인 처리로 표시한다")
    void aloneCanReviewOwnSubmission() {
        long submission = ownPendingSubmission();
        String reviews = "/api/v1/exam-submissions/" + submission + "/reviews";

        assertThat(post(reviews, "{\"action\": \"APPROVED\"}")).hasStatus(HttpStatus.CREATED);
        assertThat(post(reviews, "{\"action\": \"APPROVAL_REVOKED\", \"reason\": \"사유(가짜)\"}"))
                .hasStatus(HttpStatus.CREATED);
        assertThat(post(reviews, "{\"action\": \"REJECTED\", \"reason\": \"사유(가짜)\"}"))
                .hasStatus(HttpStatus.CREATED);

        JsonNode data = data(get("/api/v1/exam-submissions/" + submission));
        assertThat(data.path("ownRecord").asBoolean()).isTrue();
        assertThat(data.path("selfHandlingBlocked").asBoolean()).isFalse();
        assertThat(data.path("reviews").size()).isEqualTo(3);
        data.path("reviews").forEach(review -> assertThat(review.path("selfHandled").asBoolean()).isTrue());
    }

    @Test
    @DisplayName("UT-BE-HEALTH-231 혼자면 본인 결과지가 후보에 본인 표시로 나오고 사후관리 대상으로 지정할 수 있다")
    void aloneCanDesignateSelf() {
        long submission = insertApprovedSubmission(healthAssignment, healthAccountId, "2026-12-01 01:00:00",
                "GENERAL_DISEASE_SUSPECTED");

        JsonNode candidates = data(get("/api/v1/follow-up-candidates"));
        assertThat(candidates.path("totalCount").longValue()).isEqualTo(1);
        assertThat(candidates.path("items").path(0).path("ownRecord").asBoolean()).isTrue();

        assertThat(designate(submission)).hasStatus(HttpStatus.CREATED);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-232 혼자면 본인 건의 초안 작성·검토·발송·관리 완료를 끝까지 할 수 있다")
    void aloneCanFinishOwnCase() {
        long caseId = ownCase("PENDING");

        MvcTestResult created = post("/api/v1/follow-up-cases/" + caseId + "/drafts", "{}");
        assertThat(created).hasStatus(HttpStatus.CREATED);
        long draftId = data(created).path("draftId").longValue();
        assertThat(patch("/api/v1/follow-up-drafts/" + draftId, "{\"reviewCompleted\": true}"))
                .hasStatus(HttpStatus.OK);
        assertThat(data(get("/api/v1/follow-up-drafts/" + draftId)).path("selfHandlingBlocked").asBoolean())
                .isFalse();

        MvcTestResult sent = send(caseId, draftId);
        assertThat(sent).hasStatus2xxSuccessful();
        long notificationId = data(sent).path("notificationId").longValue();
        flush();
        JsonNode guidance = data(get("/api/v1/follow-up-guidances/" + notificationId));
        assertThat(guidance.path("ownRecord").asBoolean()).isTrue();
        assertThat(guidance.path("selfHandled").asBoolean()).isTrue();

        assertThat(close(caseId, "COMPLETED")).hasStatus(HttpStatus.OK);
        flush();
        JsonNode detail = data(get("/api/v1/follow-up-cases/" + caseId));
        assertThat(detail.path("status").asString()).isEqualTo("COMPLETED");
        assertThat(detail.path("selfHandled").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-233 혼자면 본인 상담을 등록·완료할 수 있다")
    void aloneCanConsultSelf() {
        long caseId = ownCase("IN_PROGRESS");

        MvcTestResult created = registerConsultation(caseId);
        assertThat(created).hasStatus(HttpStatus.CREATED);
        long consultationId = data(created).path("consultationId").longValue();
        assertThat(patch("/api/v1/follow-up-consultations/" + consultationId,
                "{\"status\":\"COMPLETED\",\"memo\":\"확인함(가짜)\"}")).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-234 혼자면 본인의 실패한 안내를 다시 보내고 추가검진을 다시 알릴 수 있다")
    void aloneCanRetryAndRemindSelf() {
        long caseId = ownCase("IN_PROGRESS");
        long notificationId = insertFailedGuidance(caseId, insertDraft(caseId, null, true));
        long additional = insertAdditionalAssignment(healthEmployeeId, 1, "2020-01-06", caseId);

        assertThat(post("/api/v1/notifications/" + notificationId + "/deliveries", "{}"))
                .hasStatus2xxSuccessful();
        assertThat(post("/api/v1/exam-assignments/" + additional + "/reminders", "{}"))
                .hasStatus2xxSuccessful();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-235 혼자면 안내 전인 본인 건의 지정을 취소할 수 있다")
    void aloneCanCancelOwnCase() {
        long caseId = ownCase("PENDING");

        assertThat(close(caseId, "CANCELED")).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-236 다른 보건 담당자가 있으면 본인 건의 초안을 만들거나 고칠 수 없다(403)")
    void colleagueBlocksOwnDraft() {
        long caseId = ownCase("PENDING");
        long draftId = insertDraft(caseId, null, false);
        addColleague();

        assertForbidden(post("/api/v1/follow-up-cases/" + caseId + "/drafts", "{}"));
        assertForbidden(patch("/api/v1/follow-up-drafts/" + draftId, "{\"reviewCompleted\": true}"));
        assertThat(fakeAi.calls).isZero();
        assertThat(draftCount(caseId)).isEqualTo(1);
        flush();
        assertThat(count("SELECT COUNT(*) FROM follow_up_drafts WHERE id = ? AND reviewed_at IS NULL", draftId))
                .isEqualTo(1);
        assertThat(data(get("/api/v1/follow-up-drafts/" + draftId)).path("selfHandlingBlocked").asBoolean())
                .isTrue();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-237 다른 보건 담당자가 있으면 본인 안내를 보내거나 다시 보낼 수 없다(403)")
    void colleagueBlocksOwnGuidance() {
        long caseId = ownCase("IN_PROGRESS");
        long draftId = insertDraft(caseId, null, true);
        long notificationId = insertFailedGuidance(caseId, draftId);
        addColleague();

        assertForbidden(send(caseId, draftId));
        assertForbidden(post("/api/v1/notifications/" + notificationId + "/deliveries", "{}"));
        flush();
        assertThat(count("SELECT COUNT(*) FROM notifications WHERE follow_up_case_id = ?", caseId)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM notification_deliveries WHERE notification_id = ?", notificationId))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-238 다른 보건 담당자가 있으면 본인에게 추가검진을 다시 알릴 수 없다(403)")
    void colleagueBlocksOwnReminder() {
        long caseId = ownCase("IN_PROGRESS");
        long additional = insertAdditionalAssignment(healthEmployeeId, 1, "2020-01-06", caseId);
        addColleague();

        assertForbidden(post("/api/v1/exam-assignments/" + additional + "/reminders", "{}"));
        assertThat(count("SELECT COUNT(*) FROM notifications WHERE exam_assignment_id = ?", additional)).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-239 다른 보건 담당자가 있으면 본인 건을 관리 완료하거나 지정 취소할 수 없다(403)")
    void colleagueBlocksOwnClose() {
        long caseId = ownCase("IN_PROGRESS");
        addColleague();

        assertForbidden(close(caseId, "COMPLETED"));
        assertForbidden(close(caseId, "CANCELED"));
        flush();
        assertThat(count("SELECT COUNT(*) FROM follow_up_cases WHERE id = ? AND status = 'IN_PROGRESS'", caseId))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-240 동료가 퇴사하거나 역할이 바뀌거나 비활성이 되면 바로 본인 건을 처리할 수 있다")
    void blockedOnlyWhileColleagueCanWork() {
        long caseId = ownCase("IN_PROGRESS");
        long colleague = addColleague();
        assertThat(blocked(caseId)).isTrue();

        String[][] changes = {
                {"UPDATE employees SET ended_at = NOW() WHERE id = (SELECT employee_id FROM accounts WHERE id = ?)",
                        "UPDATE employees SET ended_at = NULL WHERE id = (SELECT employee_id FROM accounts WHERE id = ?)"},
                {"UPDATE accounts SET role = 'EMPLOYEE' WHERE id = ?",
                        "UPDATE accounts SET role = 'HEALTH_MANAGER' WHERE id = ?"},
                {"UPDATE accounts SET disabled_at = NOW() WHERE id = ?",
                        "UPDATE accounts SET disabled_at = NULL WHERE id = ?"}};
        for (String[] change : changes) {
            jdbc.update(change[0], colleague);
            assertThat(blocked(caseId)).as(change[0]).isFalse();
            jdbc.update(change[1], colleague);
            assertThat(blocked(caseId)).as(change[1]).isTrue();
        }

        jdbc.update("UPDATE accounts SET role = 'EMPLOYEE' WHERE id = ?", colleague);
        assertThat(close(caseId, "COMPLETED")).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-HEALTH-241 다른 기업의 보건 담당자는 세지 않는다")
    void otherCompanyHealthManagerIsNotCounted() {
        long caseId = ownCase("IN_PROGRESS");
        long otherAssignment = insertOtherCompanyAssignment();
        jdbc.update("INSERT INTO accounts (employee_id, email, email_verified_at, password_hash, role) "
                + "SELECT employee_id, 'other-health@teamwell.test', NOW(), '{noop}fake', 'HEALTH_MANAGER' "
                + "FROM exam_assignments WHERE id = ?", otherAssignment);

        assertThat(blocked(caseId)).isFalse();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-242 AI 초안을 만드는 동안 다른 보건 담당자가 생기면 저장하지 않는다(403)")
    void colleagueAddedWhileGeneratingBlocksSave() {
        long caseId = ownCase("PENDING");
        fakeAi.duringGenerate = this::addColleague;

        assertForbidden(post("/api/v1/follow-up-cases/" + caseId + "/drafts", "{}"));
        assertThat(fakeAi.calls).isEqualTo(1);
        assertThat(draftCount(caseId)).isZero();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-243 본인이 처리한 기록은 동료에게도 본인 처리로 보이고, 동료는 그 건을 처리할 수 있다")
    void colleagueSeesSelfHandledRecords() {
        long submission = ownPendingSubmission();
        assertThat(post("/api/v1/exam-submissions/" + submission + "/reviews", "{\"action\": \"APPROVED\"}"))
                .hasStatus(HttpStatus.CREATED);
        long caseId = insertCase(healthAssignment, submission, healthEmployeeId, "IN_PROGRESS");
        long colleague = addColleague();
        // 시드 계정과 같은 비밀번호로 동료가 로그인할 수 있게 한다.
        jdbc.update("UPDATE accounts a JOIN accounts seed ON seed.id = ? SET a.password_hash = seed.password_hash "
                + "WHERE a.id = ?", healthAccountId, colleague);
        String colleagueToken = login(COLLEAGUE_EMAIL);

        JsonNode submissionDetail = data(get("/api/v1/exam-submissions/" + submission, colleagueToken));
        assertThat(submissionDetail.path("ownRecord").asBoolean()).isFalse();
        assertThat(submissionDetail.path("reviews").path(0).path("selfHandled").asBoolean()).isTrue();

        JsonNode caseDetail = data(get("/api/v1/follow-up-cases/" + caseId, colleagueToken));
        assertThat(caseDetail.path("selfHandlingBlocked").asBoolean()).isFalse();
        assertThat(caseDetail.path("selfHandled").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-244 동료만 처리한 본인 건은 본인 처리가 아니고, 본인의 처리 기록이 하나라도 있으면 본인 처리다")
    void selfHandledOnlyWithOwnRecord() {
        long colleague = addColleague();
        long submission = ownPendingSubmission();
        long caseId = insertCase(healthAssignment, submission, healthEmployeeId, "IN_PROGRESS");
        jdbc.update("UPDATE follow_up_cases SET designated_by_account_id = ? WHERE id = ?", colleague, caseId);
        long additional = insertAdditionalAssignment(healthEmployeeId, 1, "2020-01-06", caseId);
        assertThat(selfHandled(caseId)).isFalse();

        String[][] records = {
                {"INSERT INTO follow_up_drafts (follow_up_case_id, generated_body, reviewed_by_account_id, "
                        + "reviewed_at) VALUES (" + caseId + ", '초안(가짜)', ?, NOW())",
                        "DELETE FROM follow_up_drafts WHERE follow_up_case_id = " + caseId},
                {"INSERT INTO notifications (follow_up_case_id, created_by_account_id, notification_type, title, body) "
                        + "VALUES (" + caseId + ", ?, 'CONSULTATION_SCHEDULE', '안내(가짜)', '본문(가짜)')",
                        "DELETE FROM notifications WHERE follow_up_case_id = " + caseId},
                {"INSERT INTO notifications (exam_assignment_id, created_by_account_id, notification_type, title, body) "
                        + "VALUES (" + additional + ", ?, 'EXAM_REMINDER', '안내(가짜)', '본문(가짜)')",
                        "DELETE FROM notifications WHERE exam_assignment_id = " + additional},
                {"INSERT INTO follow_up_consultations (follow_up_case_id, scheduled_at, location, "
                        + "created_by_account_id) VALUES (" + caseId + ", '2099-01-05 05:00:00', '보건실', ?)",
                        "DELETE FROM follow_up_consultations WHERE follow_up_case_id = " + caseId}};
        for (String[] record : records) {
            jdbc.update(record[0], healthAccountId);
            assertThat(selfHandled(caseId)).as(record[0]).isTrue();
            jdbc.update(record[1]);
            assertThat(selfHandled(caseId)).as(record[1]).isFalse();
        }
    }

    private boolean selfHandled(long caseId) {
        // 상세 조회는 차단 여부와 상관없이 읽을 수 있다.
        return data(get("/api/v1/follow-up-cases/" + caseId)).path("selfHandled").asBoolean();
    }

    private long addColleague() {
        return insertSecondHealthManager(companyId(), COLLEAGUE_EMAIL);
    }

    private long ownPendingSubmission() {
        long submission = insertSubmission(healthAssignment, healthAccountId, "2026-12-01 01:00:00", "SUCCEEDED",
                "2026-11-20");
        insertJudgment(submission, "GENERAL_DISEASE_SUSPECTED");
        return submission;
    }

    private long ownCase(String status) {
        return insertApprovedCase(healthAssignment, healthEmployeeId, healthAccountId, status);
    }

    private MvcTestResult designate(long submissionId) {
        return post("/api/v1/follow-up-cases",
                "{\"submissionId\": " + submissionId + ", \"designationReason\": \"지정 사유(가짜)\"}");
    }

    private MvcTestResult send(long caseId, long draftId) {
        return post("/api/v1/follow-up-cases/" + caseId + "/guidances",
                "{\"draftId\": " + draftId + ", \"title\": \"안내(가짜)\", \"needsAdditionalExam\": false}");
    }

    private MvcTestResult close(long caseId, String targetStatus) {
        return patch("/api/v1/follow-up-cases/" + caseId, "{\"status\": \"" + targetStatus + "\"}");
    }

    private MvcTestResult registerConsultation(long caseId) {
        return post("/api/v1/follow-up-cases/" + caseId + "/consultations",
                "{\"scheduledAt\": \"2099-01-05T05:00:00Z\", \"location\": \"보건실\"}");
    }

    private boolean blocked(long caseId) {
        return data(get("/api/v1/follow-up-cases/" + caseId)).path("selfHandlingBlocked").asBoolean();
    }

    private JsonNode data(MvcTestResult result) {
        return body(result).path("data");
    }

    private void assertForbidden(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(errorCode(result)).isEqualTo("FORBIDDEN");
    }
}
