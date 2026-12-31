package com.teamwell.backend.examsubmission;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/** 사진 제출을 끈 서버(배포 기본값)의 동작. MySQL이 필요하다. */
@SpringBootTest(properties = "teamwell.exam-submission.photo-enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class MyExamPhotoSubmissionDisabledTest {

    @TempDir
    static Path pdfDir;

    @DynamicPropertySource
    static void pdfStorageDir(DynamicPropertyRegistry registry) {
        registry.add("teamwell.pdf.storage-dir", () -> pdfDir.toString());
    }

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${teamwell.exam-submission.consent-policy-version}")
    private String consentVersion;

    @Test
    @DisplayName("UT-BE-EMP-065 사진 제출을 끈 서버는 사진을 415로 거절하고 PDF만 받으며 상세에 false를 준다")
    void acceptsOnlyPdf() {
        var support = new ExamSubmissionTestSupport(mvc, jdbc, objectMapper);
        String token = support.login(ExamSubmissionTestSupport.EMPLOYEE_EMAIL);
        jdbc.update("INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no) "
                + "VALUES (?, 1904, 'ADDITIONAL', 1)",
                support.employeeIdByEmail(ExamSubmissionTestSupport.EMPLOYEE_EMAIL));
        long assignmentId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        String uri = "/api/v1/employees/me/exam-assignments/" + assignmentId;
        var pdf = new MockMultipartFile("file", "a.pdf", "application/pdf",
                "%PDF-1.7".getBytes(StandardCharsets.US_ASCII));

        MvcTestResult detail = mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
        assertThat(objectMapper.readTree(detail.getResponse().getContentAsByteArray())
                .path("data").path("photoSubmissionEnabled").asBoolean(true)).isFalse();
        assertThat(submit(uri, FakePhotos.jpeg(10, 10, Color.RED), token))
                .hasStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        assertThat(submit(uri, pdf, token)).hasStatus(HttpStatus.ACCEPTED);
    }

    private MvcTestResult submit(String uri, MockMultipartFile file, String token) {
        return mvc.post().uri(uri + "/submissions").multipart().file(file)
                .param("consentAgreed", "true").param("consentPolicyVersion", consentVersion)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
    }
}
