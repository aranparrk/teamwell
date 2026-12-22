package com.teamwell.backend.examsubmission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;

import com.teamwell.backend.accesslog.HealthDataAccessLog;
import com.teamwell.backend.accesslog.HealthDataAccessLogRepository;
import org.junit.jupiter.api.BeforeEach;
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
 * 열람 기록을 저장하지 못하면 상세 내용과 PDF도 돌려주지 않는지 확인한다(HEALTH 명세 2.1, 3.5).
 * 기록 저장소만 가짜로 바꾸므로 앱 전체 설정이 달라져 별도 클래스로 둔다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class ExamSubmissionAccessLogFailureTest {

    @MockitoBean
    private HealthDataAccessLogRepository accessLogRepository;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    private ExamSubmissionTestSupport support;
    private String healthToken;
    private long submission;

    @BeforeEach
    void setUp() {
        support = new ExamSubmissionTestSupport(mvc, jdbc, objectMapper);
        healthToken = support.login(ExamSubmissionTestSupport.HEALTH_EMAIL);
        long employeeId = support.employeeIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        submission = support.insertSubmission(support.regularAssignmentId(employeeId),
                support.accountIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL), "2026-12-17 05:00:00",
                "SUCCEEDED", "2026-11-20", "sample.pdf");
        support.insertJudgment(submission, "NORMAL_A");
        when(accessLogRepository.saveAndFlush(any(HealthDataAccessLog.class)))
                .thenThrow(new IllegalStateException("기록 저장 실패(테스트)"));
    }

    @Test
    @DisplayName("UT-BE-HEALTH-018 열람 기록 저장에 실패하면 상세 내용을 돌려주지 않고 500 INTERNAL_ERROR다")
    void detailIsNotReturnedWhenLogFails() {
        MvcTestResult result = get("/api/v1/exam-submissions/" + submission);

        assertThat(result).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "INTERNAL_ERROR"}}
                """);
        assertThat(new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8))
                .doesNotContain("예시 소견", "NORMAL_A", "테스트직원일");
    }

    @Test
    @DisplayName("UT-BE-HEALTH-019 열람 기록 저장에 실패하면 PDF 파일도 보내지 않고 500 INTERNAL_ERROR다")
    void pdfIsNotReturnedWhenLogFails() {
        MvcTestResult result = get("/api/v1/exam-submissions/" + submission + "/pdf");

        assertThat(result).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "INTERNAL_ERROR"}}
                """);
        assertThat(result.getResponse().getContentType()).doesNotContain("pdf");
    }

    private MvcTestResult get(String path) {
        return mvc.get().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + healthToken).exchange();
    }
}
