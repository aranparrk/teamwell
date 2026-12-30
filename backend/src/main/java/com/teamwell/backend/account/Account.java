package com.teamwell.backend.account;

import java.time.LocalDateTime;

import com.teamwell.backend.employee.Employee;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.util.StringUtils;

/**
 * 로그인 계정(accounts). 사용자당 개인 계정 하나, 역할 하나.
 * <p>
 * employee가 null인 경우: 운영자, 또는 퇴사로 소속이 해제된 임직원 계정.
 * 운영자 외 계정은 유효한 소속(employee가 있고 퇴사 전)이 있어야 로그인할 수 있다.
 */
@Entity
@Table(name = "accounts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // employee_id에 UNIQUE가 있어 명부 한 행에 계정은 최대 하나다.
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id", unique = true)
    private Employee employee;

    // 앞뒤 공백 제거 + 소문자로 저장해야 한다(DB CHECK 제약).
    @Column(nullable = false, length = 254)
    private String email;

    @Column(name = "email_verified_at")
    private LocalDateTime emailVerifiedAt;

    // Google 전용 계정은 null이다.
    @Column(name = "password_hash")
    private String passwordHash;

    @Column(name = "google_subject")
    private String googleSubject;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountRole role;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "disabled_at")
    private LocalDateTime disabledAt;

    /** 임직원 계정을 만든다. 이메일 소유는 확인하지 않았으므로 emailVerifiedAt은 비워 둔다(AUTH 명세 API-AUTH-013). */
    public static Account createEmployee(Employee employee, String normalizedEmail, String passwordHash) {
        Account account = new Account();
        account.employee = employee;
        account.email = normalizedEmail;
        account.passwordHash = passwordHash;
        account.role = AccountRole.EMPLOYEE;
        return account;
    }

    /** 초대 링크로 가입한 최초 인사 담당자 계정을 만든다. 로그인 이메일의 소유는 확인하지 않아 emailVerifiedAt은 비워 둔다. */
    public static Account createCompanyAdmin(Employee employee, String normalizedEmail, String passwordHash) {
        Account account = createEmployee(employee, normalizedEmail, passwordHash);
        account.role = AccountRole.COMPANY_ADMIN;
        return account;
    }

    /** Google 계정을 연결한다. sub는 Google이 사용자마다 주는 바뀌지 않는 값이다. */
    public void linkGoogle(String googleSubject) {
        this.googleSubject = googleSubject;
    }

    /** 이메일의 주인이 맞는지 확인된 시각을 적는다. */
    public void markEmailVerified(LocalDateTime now) {
        this.emailVerifiedAt = now;
    }

    /** 새 비밀번호의 해시로 바꾼다. 원문을 넘기지 않는다. */
    public void changePassword(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
    }

    /** 같은 회사 인사 담당자가 계정 권한을 변경합니다. */
    public void changeRole(AccountRole role) {
        this.role = role;
    }

    /** 퇴사로 소속이 비어 있는 계정을 새 회사 명부에 연결한다. 이메일·비밀번호·Google 연결은 그대로 둔다. */
    public void reaffiliate(Employee employee, AccountRole role) {
        this.employee = employee;
        this.role = role;
    }

    /** 퇴사한 임직원의 개인 계정은 유지하고 기업 소속과 역할만 해제한다. */
    public void endEmployment() {
        this.employee = null;
        this.role = AccountRole.EMPLOYEE;
    }

    /** 문자로 비밀번호를 재설정할 수 있는 계정인지 확인한다. 운영자·Google 전용·비활성·무소속 계정은 대상이 아니다(AUTH 명세 API-AUTH-017). */
    public boolean canResetPassword() {
        return passwordHash != null
                && disabledAt == null
                && role != AccountRole.OPERATOR
                && employee != null && employee.isActive()
                && StringUtils.hasText(employee.getPhoneNumber());
    }
}
