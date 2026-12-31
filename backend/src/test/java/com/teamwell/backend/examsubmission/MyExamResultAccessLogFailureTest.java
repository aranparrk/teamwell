package com.teamwell.backend.examsubmission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;

import com.teamwell.backend.accesslog.HealthDataAccessLog;
import com.teamwell.backend.accesslog.HealthDataAccessLogRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * 열람 기록을 저장하지 못하면 내 검진 결과 상세와 이전 직장 목록도 돌려주지 않는지 확인한다(API-EMP-009, 010).
 * 기록 저장소만 가짜로 바꾸므로 앱 전체 설정이 달라져 별도 클래스로 둔다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class MyExamResultAccessLogFailureTest {

    @MockitoBean
    private HealthDataAccessLogRepository accessLogRepository;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("UT-BE-EMP-055 열람 기록 저장에 실패하면 결과를 돌려주지 않고 500 INTERNAL_ERROR다")
    void detailIsNotReturnedWhenLogFails() {
        var support = new ExamSubmissionTestSupport(mvc, jdbc, objectMapper);
        String token = support.login(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        long employeeId = support.employeeIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        long id = support.insertSubmission(support.regularAssignmentId(employeeId),
                support.accountIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL), "2026-12-17 05:00:00",
                "SUCCEEDED", "2026-11-20", "fake.pdf");
        support.insertJudgment(id, "NORMAL_A");
        support.insertReview(id, support.accountIdByEmail(ExamSubmissionTestSupport.HEALTH_EMAIL), "APPROVED", null);
        when(accessLogRepository.saveAndFlush(any(HealthDataAccessLog.class)))
                .thenThrow(new IllegalStateException("기록 저장 실패(테스트)"));

        MvcTestResult result = mvc.get().uri("/api/v1/employees/me/exam-results/" + id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();

        assertThat(result).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "INTERNAL_ERROR"}}
                """);
        assertThat(new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8))
                .doesNotContain("예시 소견", "NORMAL_A");
    }

    @Test
    @DisplayName("UT-BE-EMP-089 열람 기록 저장에 실패하면 이전 직장 목록도 돌려주지 않고 500 INTERNAL_ERROR다")
    void previousListIsNotReturnedWhenLogFails() {
        var support = new ExamSubmissionTestSupport(mvc, jdbc, objectMapper);
        String token = support.login(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        long accountId = support.accountIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        long assignmentId = support.insertOtherCompanyAssignment(1903);
        jdbc.update("INSERT INTO employee_affiliation_history (employee_id, account_id, ended_at) "
                + "SELECT employee_id, ?, '2025-06-30 09:00:00' FROM exam_assignments WHERE id = ?",
                accountId, assignmentId);
        long id = support.insertSubmission(assignmentId, accountId, "2026-01-02 01:00:00", "SUCCEEDED",
                "1903-05-01", "fake.pdf");
        support.insertJudgment(id, "NORMAL_A");
        support.insertReview(id, support.accountIdByEmail(ExamSubmissionTestSupport.HEALTH_EMAIL), "APPROVED", null);
        when(accessLogRepository.saveAndFlush(any(HealthDataAccessLog.class)))
                .thenThrow(new IllegalStateException("기록 저장 실패(테스트)"));

        MvcTestResult result = mvc.get().uri("/api/v1/employees/me/previous-exam-results")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();

        assertThat(result).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "INTERNAL_ERROR"}}
                """);
        assertThat(new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8))
                .doesNotContain("다른기업(가짜)", "NORMAL_A");
    }
}
