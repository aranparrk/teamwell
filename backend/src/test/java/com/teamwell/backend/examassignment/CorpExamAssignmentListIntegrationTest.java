package com.teamwell.backend.examassignment;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamwell.backend.auth.LoginRequest;
import java.io.ByteArrayInputStream;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.Instant;
import java.util.UUID;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 실제 MySQL에서 기업 검진 대상 목록을 조회한다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class CorpExamAssignmentListIntegrationTest {

    private static final String COMPANY_ADMIN_EMAIL = "hr@teamwell.test";
    private static final String SEED_PASSWORD = "teamwell-local-pass";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EntityManager entityManager;

    private String companyAdminToken;
    private long companyId;
    private int examYear;
    private long attendanceAssignmentId;

    @BeforeEach
    void setUp() {
        MvcTestResult login = mvc.post().uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-CSRF-Protection", "1")
                .content(objectMapper.writeValueAsString(new LoginRequest(COMPANY_ADMIN_EMAIL, SEED_PASSWORD)))
                .exchange();
        assertThat(login).hasStatus(HttpStatus.OK);
        companyAdminToken = objectMapper.readTree(login.getResponse().getContentAsByteArray())
                .path("data").path("accessToken").asString();
        companyId = jdbc.queryForObject("""
                SELECT e.company_id FROM accounts a
                JOIN employees e ON e.id = a.employee_id
                WHERE a.email = ?
                """, Long.class, COMPANY_ADMIN_EMAIL);
        Long assignmentYear = jdbc.queryForObject("""
                SELECT a.exam_year FROM exam_assignments a
                JOIN employees e ON e.id = a.employee_id
                WHERE e.company_id = ? AND e.ended_at IS NULL AND a.exam_type = 'REGULAR'
                ORDER BY a.id LIMIT 1
                """, Long.class, companyId);
        examYear = assignmentYear == null ? LocalDate.now().getYear() : assignmentYear.intValue();
        attendanceAssignmentId = jdbc.queryForObject("""
                SELECT a.id FROM exam_assignments a
                JOIN employees e ON e.id = a.employee_id
                WHERE e.company_id = ? AND e.ended_at IS NULL AND a.exam_year = ?
                  AND a.exam_type = 'REGULAR' AND a.round_no = 1
                ORDER BY a.id LIMIT 1
                """, Long.class, companyId, examYear);
    }

    @Test
    @DisplayName("UT-BE-CORP-069 MySQL에서 검진 대상 목록을 읽기 전용 조회한다")
    void readsAssignmentListInReadOnlyTransaction() {
        MvcTestResult result = mvc.get().uri("/api/v1/exam-assignments?examYear=" + examYear)
                .header("Authorization", "Bearer " + companyAdminToken)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("data");
        assertThat(data.path("page").asInt()).isZero();
        assertThat(data.path("items").isArray()).isTrue();
        if (!data.path("items").isEmpty()) {
            JsonNode item = data.path("items").get(0);
            assertThat(item.path("examYear").asInt()).isEqualTo(examYear);
            assertThat(item.path("employeeName").asString()).isNotBlank();
            assertThat(item.has("name")).isFalse();
            assertThat(item.path("examType").asString()).isEqualTo("REGULAR");
            assertThat(item.has("reportedExamOn")).isTrue();
            assertThat(item.has("completedAt")).isTrue();
            assertThat(item.path("reviewStatus").asString()).isEqualTo("NOT_SUBMITTED");
        }
    }

    @Test
    @DisplayName("UT-BE-CORP-071 대상 지정 응답은 201과 요청 대상 수를 반환한다")
    void assignsTargetsWithCreatedStatusAndRequestedCount() {
        Long employeeId = jdbc.queryForObject("""
                SELECT a.employee_id FROM exam_assignments a
                JOIN employees e ON e.id = a.employee_id
                WHERE e.company_id = ? AND e.ended_at IS NULL AND a.exam_year = ?
                  AND a.exam_type = 'REGULAR' AND a.round_no = 1
                ORDER BY a.id LIMIT 1
                """, Long.class, companyId, examYear);
        String request = """
                {"examYear": %d, "dueOn": "%d-12-31", "employeeIds": [%d]}
                """.formatted(examYear, examYear, employeeId);

        MvcTestResult result = mvc.post().uri("/api/v1/exam-assignments")
                .header("Authorization", "Bearer " + companyAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(request)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.CREATED);
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("data");
        assertThat(data.path("requestedCount").asInt()).isEqualTo(1);
        assertThat(data.path("createdCount").asInt()).isZero();
        assertThat(data.path("skippedCount").asInt()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-CORP-070 마감일 변경에 null을 보내면 요청을 거절한다")
    void rejectsNullDueDate() {
        Long assignmentId = jdbc.queryForObject("""
                SELECT a.id FROM exam_assignments a
                JOIN employees e ON e.id = a.employee_id
                WHERE e.company_id = ? AND e.ended_at IS NULL AND a.exam_year = ?
                  AND a.exam_type = 'REGULAR' AND a.round_no = 1
                ORDER BY a.id LIMIT 1
                """, Long.class, companyId, examYear);

        MvcTestResult result = mvc.patch().uri("/api/v1/exam-assignments/" + assignmentId)
                .header("Authorization", "Bearer " + companyAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"dueOn\":null}")
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        JsonNode error = objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("error");
        assertThat(error.path("code").asString()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    @DisplayName("UT-BE-CORP-072 완료로 확정하면 수검 완료 시각을 서버에서 기록한다")
    void confirmsCompletionAndRecordsServerTime() {
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'PENDING_CONFIRMATION', "
                + "reported_exam_on = ?, completed_at = NULL WHERE id = ?", LocalDate.now().minusDays(1),
                attendanceAssignmentId);
        Instant beforeRequest = Instant.now().minusSeconds(1);

        MvcTestResult result = confirmAttendance(attendanceAssignmentId, "COMPLETED");

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("data");
        assertThat(data.path("attendanceStatus").asString()).isEqualTo("COMPLETED");
        assertThat(data.path("completedAt").isString()).isTrue();
        Instant completedAt = Instant.parse(data.path("completedAt").asString());
        assertThat(completedAt).isAfterOrEqualTo(beforeRequest);
        assertThat(completedAt).isBeforeOrEqualTo(Instant.now().plusSeconds(1));
        entityManager.flush();
        assertThat(storedCompletedAt(attendanceAssignmentId)).isNotNull();
    }

    @Test
    @DisplayName("UT-BE-CORP-073 완료가 아닌 상태로 바꾸면 완료 시각을 비운다")
    void clearsCompletionTimeWhenStatusIsNotCompleted() {
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'COMPLETED', completed_at = UTC_TIMESTAMP() "
                + "WHERE id = ?", attendanceAssignmentId);

        MvcTestResult result = confirmAttendance(attendanceAssignmentId, "EXCLUDED");

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("data");
        assertThat(data.path("attendanceStatus").asString()).isEqualTo("EXCLUDED");
        assertThat(data.path("completedAt").isNull()).isTrue();
        entityManager.flush();
        assertThat(storedCompletedAt(attendanceAssignmentId)).isNull();
    }

    @Test
    @DisplayName("UT-BE-CORP-074 확인 대기는 수검 상태 확정 요청으로 보낼 수 없다")
    void rejectsPendingConfirmationAsFinalStatus() {
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'PENDING_CONFIRMATION', "
                + "reported_exam_on = ?, completed_at = NULL WHERE id = ?",
                LocalDate.now().minusDays(1), attendanceAssignmentId);

        MvcTestResult result = confirmAttendance(attendanceAssignmentId, "PENDING_CONFIRMATION");

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        JsonNode error = objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("error");
        assertThat(error.path("code").asString()).isEqualTo("VALIDATION_FAILED");
        assertThat(storedAttendanceStatus(attendanceAssignmentId)).isEqualTo("PENDING_CONFIRMATION");
    }

    @Test
    @DisplayName("UT-BE-CORP-075 다른 기업의 검진 대상은 수검 상태를 변경할 수 없다")
    void hidesOtherCompanyAssignment() {
        String businessNumber = UUID.randomUUID().toString().replaceAll("[^0-9]", "").substring(0, 10);
        jdbc.update("INSERT INTO companies (name, business_registration_no) VALUES (?, ?)",
                "테스트 타사", businessNumber);
        Long otherCompanyId = jdbc.queryForObject("SELECT id FROM companies WHERE business_registration_no = ?",
                Long.class, businessNumber);
        jdbc.update("INSERT INTO employees (company_id, employee_no, name) VALUES (?, 'OTHER-0001', '테스트 직원')",
                otherCompanyId);
        Long otherEmployeeId = jdbc.queryForObject("SELECT id FROM employees WHERE company_id = ? AND employee_no = ?",
                Long.class, otherCompanyId, "OTHER-0001");
        jdbc.update("INSERT INTO exam_assignments "
                + "(employee_id, exam_year, exam_type, round_no, attendance_status, reported_exam_on) "
                + "VALUES (?, ?, 'REGULAR', 1, 'PENDING_CONFIRMATION', ?)",
                otherEmployeeId, examYear, LocalDate.now().minusDays(1));
        Long otherAssignmentId = jdbc.queryForObject("SELECT id FROM exam_assignments WHERE employee_id = ?",
                Long.class, otherEmployeeId);

        MvcTestResult result = confirmAttendance(otherAssignmentId, "COMPLETED");

        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
        JsonNode error = objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("error");
        assertThat(error.path("code").asString()).isEqualTo("RESOURCE_NOT_FOUND");
        assertThat(storedAttendanceStatus(otherAssignmentId)).isEqualTo("PENDING_CONFIRMATION");
    }

    @Test
    @DisplayName("UT-BE-CORP-077 추가검진 대상의 수검 상태 변경은 409로 거절한다")
    void rejectsAdditionalExamAssignment() {
        Long employeeId = jdbc.queryForObject("SELECT employee_id FROM exam_assignments WHERE id = ?",
                Long.class, attendanceAssignmentId);
        Integer nextRound = jdbc.queryForObject("""
                SELECT COALESCE(MAX(round_no), 0) + 1 FROM exam_assignments
                WHERE employee_id = ? AND exam_year = ? AND exam_type = 'ADDITIONAL'
                """, Integer.class, employeeId, examYear);
        jdbc.update("INSERT INTO exam_assignments "
                + "(employee_id, exam_year, exam_type, round_no, attendance_status, reported_exam_on) "
                + "VALUES (?, ?, 'ADDITIONAL', ?, 'PENDING_CONFIRMATION', ?)",
                employeeId, examYear, nextRound, LocalDate.now().minusDays(1));
        Long additionalAssignmentId = jdbc.queryForObject("""
                SELECT id FROM exam_assignments
                WHERE employee_id = ? AND exam_year = ? AND exam_type = 'ADDITIONAL' AND round_no = ?
                """, Long.class, employeeId, examYear, nextRound);

        MvcTestResult result = confirmAttendance(additionalAssignmentId, "COMPLETED");

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        JsonNode error = objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("error");
        assertThat(error.path("code").asString()).isEqualTo("INVALID_STATE");
        assertThat(storedAttendanceStatus(additionalAssignmentId)).isEqualTo("PENDING_CONFIRMATION");
    }

    @Test
    @DisplayName("UT-BE-CORP-079 같은 완료 상태 재요청은 200이고 기존 완료 시각을 유지한다")
    void keepsCompletionTimeWhenSameStatusIsRequestedAgain() {
        String completedAt = "2026-12-20 03:04:05";
        jdbc.update("UPDATE exam_assignments SET attendance_status = 'COMPLETED', completed_at = ? WHERE id = ?",
                completedAt, attendanceAssignmentId);

        MvcTestResult result = confirmAttendance(attendanceAssignmentId, "COMPLETED");

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("data");
        assertThat(data.path("attendanceStatus").asString()).isEqualTo("COMPLETED");
        assertThat(data.path("completedAt").asString()).isEqualTo("2026-12-20T03:04:05Z");
        assertThat(storedCompletedAt(attendanceAssignmentId)).isEqualTo(completedAt);
    }

    @Test
    @DisplayName("UT-BE-CORP-119 검진 현황 엑셀은 허용된 다섯 항목만 내려받는다")
    void exportsExamStatusWithoutHealthDetails() throws Exception {
        MvcTestResult result = mvc.get().uri("/api/v1/exam-assignments/export?examYear=" + examYear)
                .header("Authorization", "Bearer " + companyAdminToken)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result.getResponse().getContentType())
                .contains("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        try (var workbook = WorkbookFactory.create(
                new ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
            var header = workbook.getSheetAt(0).getRow(0);
            assertThat(header.getLastCellNum()).isEqualTo((short) 5);
            assertThat(header.getCell(0).getStringCellValue()).isEqualTo("이름");
            assertThat(header.getCell(1).getStringCellValue()).isEqualTo("사번");
            assertThat(header.getCell(2).getStringCellValue()).isEqualTo("부서");
            assertThat(header.getCell(3).getStringCellValue()).isEqualTo("검진 상태");
            assertThat(header.getCell(4).getStringCellValue()).isEqualTo("완료일");
        }
    }

    @Test
    @DisplayName("UT-BE-CORP-120 공통 마감일 변경은 제외한 검진 대상을 건너뛴다")
    void skipsExcludedAssignmentWhenChangingCommonDueDate() {
        LocalDate originalDueOn = LocalDate.of(examYear, 11, 30);
        LocalDate changedDueOn = LocalDate.of(examYear, 12, 31);
        jdbc.update("UPDATE exam_assignments SET due_on = ? WHERE id = ?", originalDueOn, attendanceAssignmentId);
        String employeeNo = "BULK-" + UUID.randomUUID().toString().substring(0, 8);
        jdbc.update("INSERT INTO employees (company_id, employee_no, name) VALUES (?, ?, ?)",
                companyId, employeeNo, "테스트 직원");
        Long includedEmployeeId = jdbc.queryForObject(
                "SELECT id FROM employees WHERE company_id = ? AND employee_no = ?", Long.class,
                companyId, employeeNo);
        jdbc.update("INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no, attendance_status, due_on) "
                        + "VALUES (?, ?, 'REGULAR', 1, 'NOT_EXAMINED', ?)",
                includedEmployeeId, examYear, originalDueOn);
        Long includedAssignmentId = jdbc.queryForObject(
                "SELECT id FROM exam_assignments WHERE employee_id = ? AND exam_year = ? AND exam_type = 'REGULAR'",
                Long.class, includedEmployeeId, examYear);
        Integer expectedUpdatedCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM exam_assignments a
                JOIN employees e ON e.id = a.employee_id
                WHERE e.company_id = ? AND e.ended_at IS NULL AND a.exam_year = ?
                  AND a.exam_type = 'REGULAR' AND a.round_no = 1 AND a.id <> ?
                """, Integer.class, companyId, examYear, attendanceAssignmentId);
        String request = """
                {"examYear": %d, "dueOn": "%s", "excludeAssignmentIds": [%d]}
                """.formatted(examYear, changedDueOn, attendanceAssignmentId);

        MvcTestResult result = mvc.patch().uri("/api/v1/exam-assignments/due-date")
                .header("Authorization", "Bearer " + companyAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(request)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("data");
        assertThat(data.path("examYear").asInt()).isEqualTo(examYear);
        assertThat(data.path("dueOn").asString()).isEqualTo(changedDueOn.toString());
        assertThat(data.path("updatedCount").asInt()).isEqualTo(expectedUpdatedCount);
        entityManager.flush();
        assertThat(jdbc.queryForObject("SELECT due_on FROM exam_assignments WHERE id = ?", LocalDate.class,
                attendanceAssignmentId)).isEqualTo(originalDueOn);
        assertThat(jdbc.queryForObject("SELECT due_on FROM exam_assignments WHERE id = ?", LocalDate.class,
                includedAssignmentId)).isEqualTo(changedDueOn);
    }

    private MvcTestResult confirmAttendance(long assignmentId, String attendanceStatus) {
        return mvc.patch().uri("/api/v1/exam-assignments/" + assignmentId + "/attendance")
                .header("Authorization", "Bearer " + companyAdminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"attendanceStatus\":\"" + attendanceStatus + "\"}")
                .exchange();
    }

    private String storedAttendanceStatus(long assignmentId) {
        return jdbc.queryForObject("SELECT attendance_status FROM exam_assignments WHERE id = ?", String.class,
                assignmentId);
    }

    private String storedCompletedAt(long assignmentId) {
        return jdbc.queryForObject("SELECT CAST(completed_at AS CHAR) FROM exam_assignments WHERE id = ?",
                String.class, assignmentId);
    }
}
