package com.teamwell.backend.account;

import java.time.LocalDateTime;

import com.teamwell.backend.employee.Employee;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 본인 인증 한 건(auth_verifications). 인증번호와 증표는 원문 대신 변환한 값(32바이트)만 저장한다.
 */
@Entity
@Table(name = "auth_verifications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuthVerification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 가입 인증의 대상. 비밀번호 재설정은 account_id를 쓰므로 null이다(DB CHECK 제약).
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id")
    private Employee employee;

    // 비밀번호 재설정의 대상. 가입 인증은 employee_id를 쓰므로 null이다(DB CHECK 제약).
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    private Account account;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VerificationPurpose purpose;

    @Column(nullable = false, length = 254)
    private String destination;

    // DB 칸이 BINARY(32)라 JDBC 타입을 BINARY로 맞춘다.
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "token_hash", nullable = false, length = 32)
    private byte[] tokenHash;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "otp_hmac", length = 32)
    private byte[] otpHmac;

    @Column(name = "failed_attempts", nullable = false)
    private int failedAttempts;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    // 문자 발송에 성공한 마지막 시각. 실패한 발송은 기록하지 않아 바로 다시 요청할 수 있다.
    @Column(name = "last_sent_at")
    private LocalDateTime lastSentAt;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @Column(name = "used_at")
    private LocalDateTime usedAt;

    @Column(name = "revoked_at")
    private LocalDateTime revokedAt;

    /** 임직원 가입 문자 인증을 새로 시작한다. 인증번호는 이 임직원의 명부 휴대전화로 보낸다. */
    public static AuthVerification createSignupSms(Employee employee, byte[] tokenHash, byte[] otpHmac,
            LocalDateTime expiresAt) {
        AuthVerification verification = new AuthVerification();
        verification.employee = employee;
        verification.purpose = VerificationPurpose.SIGNUP_SMS;
        verification.destination = employee.getPhoneNumber();
        verification.tokenHash = tokenHash;
        verification.otpHmac = otpHmac;
        verification.expiresAt = expiresAt;
        return verification;
    }

    /** 비밀번호 재설정 인증을 새로 시작한다. 인증번호는 이 계정의 현재 소속 명부 휴대전화로 보낸다. */
    public static AuthVerification createPasswordReset(Account account, byte[] tokenHash, byte[] otpHmac,
            LocalDateTime expiresAt) {
        AuthVerification verification = new AuthVerification();
        verification.account = account;
        verification.purpose = VerificationPurpose.PASSWORD_RESET_EMAIL;
        verification.destination = account.getEmployee().getPhoneNumber();
        verification.tokenHash = tokenHash;
        verification.otpHmac = otpHmac;
        verification.expiresAt = expiresAt;
        return verification;
    }

    /**
     * 재발송할 때 증표와 인증번호만 바꾼다. 만료 시각과 실패 횟수는 처음 값을 유지한다(AUTH 명세 API-AUTH-010).
     * 그 사이 명부 번호가 바뀌었으면 새 번호로 보내므로 받는 번호도 맞춘다.
     */
    public void reissue(byte[] newTokenHash, byte[] newOtpHmac) {
        this.destination = employee.getPhoneNumber();
        this.tokenHash = newTokenHash;
        this.otpHmac = newOtpHmac;
    }

    /**
     * 비밀번호 재설정 인증번호만 새로 바꾼다. 증표·만료 시각·실패 횟수는 그대로 둔다(AUTH 명세 API-AUTH-018).
     * 그 사이 명부 번호가 바뀌었으면 새 번호로 보내므로 받는 번호도 맞춘다.
     */
    public void reissuePasswordResetCode(byte[] newOtpHmac) {
        this.destination = account.getEmployee().getPhoneNumber();
        this.otpHmac = newOtpHmac;
    }

    public void markSent(LocalDateTime now) {
        this.lastSentAt = now;
    }

    public void recordFailure() {
        this.failedAttempts++;
    }

    public void markVerified(LocalDateTime now) {
        this.verifiedAt = now;
    }

    public void markUsed(LocalDateTime now) {
        this.usedAt = now;
    }

    public void revoke(LocalDateTime now) {
        this.revokedAt = now;
    }

    /** 이 임직원의 가입에 쓸 수 있는 인증인지 확인한다. 인증한 뒤 명부 번호가 바뀌었으면 다시 인증해야 한다. */
    public boolean isUsableForSignup(Employee target) {
        return purpose == VerificationPurpose.SIGNUP_SMS
                && verifiedAt != null && usedAt == null && revokedAt == null
                && employee.getId().equals(target.getId())
                && destination.equals(target.getPhoneNumber());
    }

    /** 아직 인증번호를 입력할 수 있는 상태인지 확인한다. */
    public boolean isPending(LocalDateTime now) {
        return verifiedAt == null && revokedAt == null && now.isBefore(expiresAt);
    }
}
