package com.teamwell.backend.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;

import java.util.UUID;

import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.company.CompanyRepository;
import com.teamwell.backend.employee.EmployeeRepository;
import com.teamwell.backend.global.message.MailSender;
import com.teamwell.backend.global.message.MessageSendException;
import com.teamwell.backend.ops.dto.CompanyRegistrationResponse;
import com.teamwell.backend.ops.dto.CompanyValidationRequest;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** 실제 DB 커밋 뒤 메일 발송 실패 상태가 보존되는지 확인한다. */
@SpringBootTest
class OpsCompanyRegistrationTransactionTest {

    @Autowired
    private OpsCompanyService service;

    @Autowired
    private CompanyRepository companyRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private CompanyInvitationRepository invitationRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private MailSender mailSender;

    private Long operatorId;
    private Long companyId;
    private String operatorEmail;

    @Test
    @DisplayName("UT-BE-OPS-029 초대 메일 발송 실패 뒤 기업·담당자·FAILED 초대가 DB에 유지된다")
    void keepsCompanyWhenInvitationMailFails() {
        operatorEmail = "ops-02-" + UUID.randomUUID() + "@example.com";
        jdbcTemplate.update(
                "INSERT INTO accounts (email, password_hash, role) VALUES (?, ?, 'OPERATOR')",
                operatorEmail,
                "test-only-password-hash"
        );
        operatorId = jdbcTemplate.queryForObject(
                "SELECT id FROM accounts WHERE email = ?", Long.class, operatorEmail);

        doThrow(new MessageSendException("메일 발송 실패"))
                .when(mailSender).send(anyString(), anyString(), anyString());

        CompanyRegistrationResponse response = service.saveCompanyAndFirstAdmin(
                new CompanyValidationRequest(
                        "테스트 기업",
                        String.valueOf(1000000000 + (int) (System.nanoTime() % 899999999)),
                        "테스트 담당자",
                        "invited@example.com",
                        "TEST-" + UUID.randomUUID()
                ),
                new AuthenticatedAccount(operatorId, 1L, AccountRole.OPERATOR)
        );
        companyId = response.companyId();

        Long employeeId = invitationRepository.findFirstAdminEmployeeId(companyId).orElseThrow();
        var invitations = invitationRepository.findByEmployeeIdOrderByIdAsc(employeeId);

        assertThat(companyRepository.findById(companyId)).isPresent();
        assertThat(employeeRepository.findById(employeeId))
                .get()
                .satisfies(employee -> {
                    assertThat(employee.getCompany().getId()).isEqualTo(companyId);
                    assertThat(employee.getWorkEmail()).isNull();
                });
        assertThat(invitations).hasSize(1);
        assertThat(invitations.getFirst().getEmail()).isEqualTo("invited@example.com");
        assertThat(invitations.getFirst().getDeliveryStatus())
                .isEqualTo(CompanyInvitation.DeliveryStatus.FAILED);
        assertThat(response.invitationStatus()).isEqualTo("FAILED");
        assertThat(response.companyCode()).isNull();
    }

    @AfterEach
    void removeCreatedRows() {
        if (companyId != null) {
            invitationRepository.findFirstAdminEmployeeId(companyId).ifPresent(employeeId -> {
                invitationRepository.deleteAll(
                        invitationRepository.findByEmployeeIdOrderByIdAsc(employeeId));
                employeeRepository.deleteById(employeeId);
            });
            companyRepository.deleteById(companyId);
        }
        if (operatorId != null) {
            accountRepository.deleteById(operatorId);
        }
    }
}
