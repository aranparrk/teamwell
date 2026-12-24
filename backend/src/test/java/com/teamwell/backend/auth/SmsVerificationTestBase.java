package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.teamwell.backend.employee.EmployeeRepository;
import com.teamwell.backend.global.message.SmsSender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 가입 문자 인증 테스트의 공통 준비. 문자는 가짜 발송기로 바꿔 실제로 보내지 않는다.
 * <p>
 * 발송 실패 때 저장이 되돌려지는지, 틀린 횟수가 남는지 보려면 서비스의 트랜잭션이 진짜로 끝나야 한다.
 * 그래서 @Transactional을 붙이지 않고, 넣은 가짜 임직원과 인증 기록을 테스트마다 직접 지운다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
abstract class SmsVerificationTestBase {

    private static final String SEND_PATH = "/api/v1/auth/sms-verifications";
    private static final String EMPLOYEE_NO = "UT-SMS-0001";
    private static final Pattern CODE_PATTERN = Pattern.compile("\\[([0-9]{6})]");

    // 발송 횟수는 전화번호별로 서버 메모리에 남는다. 테스트끼리 섞이지 않게 매번 다른 가짜 번호를 쓴다.
    private static int phoneSequence = 0;

    @Autowired
    protected MockMvcTester mvc;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private AffiliationTokenProvider affiliationTokenProvider;

    @Autowired
    protected SmsCodeProvider smsCodeProvider;

    @MockitoBean
    protected SmsSender smsSender;

    protected Long employeeId;
    protected String phoneNumber;
    protected String affiliationToken;

    @BeforeEach
    void setUp() {
        deleteTestData();
        phoneNumber = "0100001%04d".formatted(phoneSequence++);
        jdbcTemplate.update("""
                INSERT INTO employees (company_id, employee_no, name, phone_number, work_email, birth_date, gender,
                                       department, job_title, joined_on)
                SELECT id, ?, '테스트문자', ?, 'sms-employee@teamwell.test', '1995-01-05', 'FEMALE',
                       '개발팀', '사원', '2024-01-05'
                FROM companies WHERE company_code = 'TW-0000-TEST'
                """, EMPLOYEE_NO, phoneNumber);
        employeeId = jdbcTemplate.queryForObject(
                "SELECT id FROM employees WHERE employee_no = ?", Long.class, EMPLOYEE_NO);
        affiliationToken = affiliationTokenProvider.createToken(
                employeeRepository.findById(employeeId).orElseThrow()).token();
    }

    @AfterEach
    void deleteTestData() {
        for (String table : new String[] {"auth_sessions", "account_term_consents", "auth_verifications"}) {
            jdbcTemplate.update("DELETE FROM " + table + """
                     WHERE account_id IN (SELECT a.id FROM accounts a JOIN employees e ON e.id = a.employee_id
                                          WHERE e.employee_no = ?)
                    """, EMPLOYEE_NO);
        }
        jdbcTemplate.update("""
                DELETE FROM accounts WHERE employee_id IN (SELECT id FROM employees WHERE employee_no = ?)
                """, EMPLOYEE_NO);
        jdbcTemplate.update("""
                DELETE FROM auth_verifications
                WHERE employee_id IN (SELECT id FROM employees WHERE employee_no = ?)
                """, EMPLOYEE_NO);
        jdbcTemplate.update("DELETE FROM employees WHERE employee_no = ?", EMPLOYEE_NO);
    }

    protected MvcTestResult send() {
        return send(affiliationToken);
    }

    protected MvcTestResult send(String token) {
        return mvc.post().uri(SEND_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SmsVerificationRequest(token)))
                .exchange();
    }

    protected void assertRateLimited(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.TOO_MANY_REQUESTS).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "RATE_LIMITED"}}
                """);
    }

    protected JsonNode data(MvcTestResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    protected String lastSentCode() {
        ArgumentCaptor<String> content = ArgumentCaptor.forClass(String.class);
        verify(smsSender, atLeastOnce()).send(eq(phoneNumber), content.capture());
        Matcher matcher = CODE_PATTERN.matcher(content.getValue());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    protected Map<String, Object> verificationRow() {
        return jdbcTemplate.queryForMap("SELECT * FROM auth_verifications WHERE employee_id = ?", employeeId);
    }

    /** 30초를 실제로 기다리지 않으려고 마지막 발송 시각을 앞으로 당긴다. */
    protected void moveLastSentBack(long seconds) {
        jdbcTemplate.update("""
                UPDATE auth_verifications SET last_sent_at = last_sent_at - INTERVAL ? SECOND
                WHERE employee_id = ?
                """, seconds, employeeId);
    }
}
