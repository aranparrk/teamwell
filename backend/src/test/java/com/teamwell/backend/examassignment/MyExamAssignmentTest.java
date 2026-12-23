package com.teamwell.backend.examassignment;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamwell.backend.auth.LoginRequest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 내 검진 일정 목록·상세(API-EMP-002, 003) 테스트. MySQL이 필요하다.
 * 테스트마다 트랜잭션을 되돌리므로 넣은 가짜 데이터는 남지 않는다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class MyExamAssignmentTest {

    private static final String BASE_URI = "/api/v1/employees/me/exam-assignments";
    private static final String SEED_PASSWORD = "teamwell-local-pass";
    private static final String EMPLOYEE1_EMAIL = "employee1@teamwell.test";
    private static final String EMPLOYEE2_EMAIL = "employee2@teamwell.test";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EntityManager entityManager;

    private String token;
    private long employeeId;
    private long regularId;
    private int year;

    @BeforeEach
    void setUp() {
        token = login(EMPLOYEE1_EMAIL);
        employeeId = employeeIdByEmail(EMPLOYEE1_EMAIL);
        regularId = regularAssignmentId(employeeId);
        year = jdbc.queryForObject("SELECT exam_year FROM exam_assignments WHERE id = ?", Integer.class, regularId);
    }

    @Test
    @DisplayName("UT-BE-EMP-001 목록은 본인 일정만 기한이 늦은 순으로 준다")
    void listReturnsOnlyMineOrderedByDueOnDesc() {
        long lastYearId = insertCompleted(year - 1);

        JsonNode data = getData(BASE_URI);

        assertThat(data.path("totalCount").asInt()).isEqualTo(2);
        assertThat(data.path("totalPages").asInt()).isEqualTo(1);
        assertThat(data.path("page").asInt()).isZero();
        assertThat(data.path("size").asInt()).isEqualTo(10);
        assertThat(data.path("items").get(0).path("assignmentId").asLong()).isEqualTo(regularId);
        JsonNode completed = data.path("items").get(1);
        assertThat(completed.path("assignmentId").asLong()).isEqualTo(lastYearId);
        assertThat(completed.path("examYear").asInt()).isEqualTo(year - 1);
        assertThat(completed.path("examType").asString()).isEqualTo("REGULAR");
        assertThat(completed.path("roundNo").asInt()).isEqualTo(1);
        assertThat(completed.path("scheduledOn").asString()).isEqualTo((year - 1) + "-09-12");
        assertThat(completed.path("dueOn").asString()).isEqualTo((year - 1) + "-12-31");
        assertThat(completed.path("reportedExamOn").asString()).isEqualTo((year - 1) + "-09-12");
        assertThat(completed.path("attendanceStatus").asString()).isEqualTo("COMPLETED");
        assertThat(completed.path("completedAt").asString()).isEqualTo((year - 1) + "-09-20T01:00:00Z");
    }

    @Test
    @DisplayName("UT-BE-EMP-002 연도·종류·수검 상태로 거르고, 맞는 일정이 없으면 빈 목록을 준다")
    void listFilters() {
        long lastYearId = insertCompleted(year - 1);

        assertThat(onlyId(BASE_URI + "?examYear=" + (year - 1))).isEqualTo(lastYearId);
        assertThat(onlyId(BASE_URI + "?attendanceStatus=NOT_EXAMINED")).isEqualTo(regularId);

        JsonNode empty = getData(BASE_URI + "?examType=ADDITIONAL");
        assertThat(empty.path("items").isArray()).isTrue();
        assertThat(empty.path("items").size()).isZero();
        assertThat(empty.path("totalCount").asInt()).isZero();
    }

    @Test
    @DisplayName("UT-BE-EMP-003 정렬 방향과 페이지를 지정할 수 있다")
    void listSortsAndPages() {
        long lastYearId = insertCompleted(year - 1);

        JsonNode first = getData(BASE_URI + "?sort=examYear,asc&page=0&size=1");
        JsonNode second = getData(BASE_URI + "?sort=examYear,asc&page=1&size=1");

        assertThat(first.path("totalPages").asInt()).isEqualTo(2);
        assertThat(first.path("items").get(0).path("assignmentId").asLong()).isEqualTo(lastYearId);
        assertThat(second.path("items").get(0).path("assignmentId").asLong()).isEqualTo(regularId);
    }

    @ParameterizedTest(name = "UT-BE-EMP-004 [{index}] {0}")
    @ValueSource(strings = {"size=101", "size=0", "page=-1", "sort=name,asc", "examType=WRONG",
            "attendanceStatus=WRONG", "examYear=99999"})
    @DisplayName("UT-BE-EMP-004 허용하지 않은 조회 조건은 400 VALIDATION_FAILED")
    void listRejectsInvalidQuery(String query) {
        assertError(get(BASE_URI + "?" + query, token), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
    }

    @Test
    @DisplayName("UT-BE-EMP-005 상세는 본인 일정 한 건을 주고, 정기검진은 사후관리 ID가 null이다")
    void detailReturnsMine() {
        JsonNode data = getData(BASE_URI + "/" + regularId);

        assertThat(data.path("assignmentId").asLong()).isEqualTo(regularId);
        assertThat(data.path("examYear").asInt()).isEqualTo(year);
        assertThat(data.path("attendanceStatus").asString()).isEqualTo("NOT_EXAMINED");
        assertThat(data.has("sourceFollowUpCaseId")).isTrue();
        assertThat(data.path("sourceFollowUpCaseId").isNull()).isTrue();
        assertThat(data.path("completedAt").isNull()).isTrue();
    }

    @Test
    @DisplayName("UT-BE-EMP-006 다른 사람의 일정과 없는 일정은 똑같이 404 RESOURCE_NOT_FOUND")
    void detailHidesOthers() {
        long othersId = regularAssignmentId(employeeIdByEmail(EMPLOYEE2_EMAIL));

        assertError(get(BASE_URI + "/" + othersId, token), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
        assertError(get(BASE_URI + "/999999999", token), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
    }

    @Test
    @DisplayName("UT-BE-EMP-007 숫자가 아닌 일정 ID는 400 VALIDATION_FAILED")
    void detailRejectsNonNumericId() {
        assertError(get(BASE_URI + "/abc", token), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
    }

    @ParameterizedTest(name = "UT-BE-EMP-008 [{index}] {0}")
    @ValueSource(strings = {"hr@teamwell.test", "health@teamwell.test"})
    @DisplayName("UT-BE-EMP-008 인사·보건 담당자도 본인 일정을 본다")
    void managersSeeTheirOwn(String email) {
        long ownId = regularAssignmentId(employeeIdByEmail(email));

        JsonNode data = data(get(BASE_URI, login(email)));

        assertThat(data.path("totalCount").asInt()).isEqualTo(1);
        assertThat(data.path("items").get(0).path("assignmentId").asLong()).isEqualTo(ownId);
    }

    @Test
    @DisplayName("UT-BE-EMP-009 소속이 없는 운영자와 로그인 뒤 퇴사한 임직원은 403 FORBIDDEN")
    void rejectsWithoutAffiliation() {
        assertError(get(BASE_URI, login("operator@teamwell.test")), HttpStatus.FORBIDDEN, "FORBIDDEN");

        jdbc.update("UPDATE employees SET ended_at = NOW() WHERE id = ?", employeeId);
        entityManager.flush();
        entityManager.clear();   // JdbcTemplate으로 바꾼 값을 JPA가 다시 읽게 한다
        assertError(get(BASE_URI, token), HttpStatus.FORBIDDEN, "FORBIDDEN");
        assertError(get(BASE_URI + "/" + regularId, token), HttpStatus.FORBIDDEN, "FORBIDDEN");
    }

    @Test
    @DisplayName("UT-BE-EMP-010 로그인하지 않으면 401 AUTH_REQUIRED")
    void requiresLogin() {
        assertError(mvc.get().uri(BASE_URI).exchange(), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
    }

    private long insertCompleted(int examYear) {
        jdbc.update("""
                INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no, scheduled_on, due_on,
                    reported_exam_on, attendance_status, completed_at)
                VALUES (?, ?, 'REGULAR', 1, ?, ?, ?, 'COMPLETED', ?)
                """, employeeId, examYear, examYear + "-09-12", examYear + "-12-31", examYear + "-09-12",
                examYear + "-09-20 01:00:00");
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private long employeeIdByEmail(String email) {
        return jdbc.queryForObject("SELECT id FROM employees WHERE work_email = ?", Long.class, email);
    }

    private long regularAssignmentId(long ownerId) {
        return jdbc.queryForObject(
                "SELECT id FROM exam_assignments WHERE employee_id = ? AND exam_type = 'REGULAR'",
                Long.class, ownerId);
    }

    private String login(String email) {
        MvcTestResult result = mvc.post().uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-CSRF-Protection", "1")
                .content(objectMapper.writeValueAsString(new LoginRequest(email, SEED_PASSWORD)))
                .exchange();
        return data(result).path("accessToken").asString();
    }

    private MvcTestResult get(String uri, String accessToken) {
        return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken).exchange();
    }

    private JsonNode getData(String uri) {
        return data(get(uri, token));
    }

    private long onlyId(String uri) {
        JsonNode items = getData(uri).path("items");
        assertThat(items.size()).isEqualTo(1);
        return items.get(0).path("assignmentId").asLong();
    }

    private JsonNode data(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.OK);
        return body(result).path("data");
    }

    private void assertError(MvcTestResult result, HttpStatus status, String code) {
        assertThat(result).hasStatus(status);
        assertThat(body(result).path("error").path("code").asString()).isEqualTo(code);
    }

    private JsonNode body(MvcTestResult result) {
        return objectMapper.readTree(result.getResponse().getContentAsByteArray());
    }
}
