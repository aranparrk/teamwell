package com.teamwell.backend.ops;

import java.time.LocalDateTime;
import java.util.Objects;

import com.teamwell.backend.account.Account;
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
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 운영자가 최초 기업 담당자에게 발급한 이메일 초대(company_invitations).
 * 초대 토큰 원문은 메일 링크에 사용하고, DB에는 해시값만 저장한다.
 */
@Entity
@Table(name = "company_invitations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CompanyInvitation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invited_by_account_id", nullable = false)
    private Account invitedBy;

    @Column(nullable = false, length = 254)
    private String email;

    // SHA-256 해시값 32바이트를 저장한다.
    @Column(name = "token_hash", nullable = false, columnDefinition = "BINARY(32)")
    private byte[] tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_status", nullable = false)
    private DeliveryStatus deliveryStatus = DeliveryStatus.PENDING;

    // DB 기본값(CURRENT_TIMESTAMP)으로 채우므로 JPA는 쓰지 않는다.
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "sent_at")
    private LocalDateTime sentAt;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "used_at")
    private LocalDateTime usedAt;

    @Column(name = "revoked_at")
    private LocalDateTime revokedAt;

    public CompanyInvitation(
            Employee employee,
            Account invitedBy,
            String email,
            byte[] tokenHash,
            LocalDateTime expiresAt
    ) {
        this.employee = Objects.requireNonNull(employee);
        this.invitedBy = Objects.requireNonNull(invitedBy);
        this.email = Objects.requireNonNull(email);
        this.tokenHash = copyTokenHash(tokenHash);
        this.expiresAt = Objects.requireNonNull(expiresAt);
    }

    /**
     * 초대 메일 발송에 성공한 시각과 발송 상태를 기록한다.
     */
    public void markSent(LocalDateTime sentAt) {
        this.deliveryStatus = DeliveryStatus.SENT;
        this.sentAt = Objects.requireNonNull(sentAt);
    }

    /**
     * 초대 메일 발송 실패 상태를 기록한다.
     */
    public void markFailed() {
        this.deliveryStatus = DeliveryStatus.FAILED;
    }

    /** API 응답에 노출할 초대 상태를 한곳에서 계산한다. DB 저장용 PENDING은 미발송으로 보여 준다. */
    public String invitationStatusAt(LocalDateTime now) {
        Objects.requireNonNull(now);
        if (usedAt != null) {
            return null;
        }
        if (revokedAt != null || deliveryStatus == DeliveryStatus.PENDING) {
            return "NOT_SENT";
        }
        if (deliveryStatus == DeliveryStatus.FAILED) {
            return DeliveryStatus.FAILED.name();
        }
        return expiresAt.isAfter(now) ? DeliveryStatus.SENT.name() : "EXPIRED";
    }

    /**
     * 재발송 등으로 더 이상 쓸 수 없게 된 초대 링크를 취소한다.
     */
    public void revoke(LocalDateTime revokedAt) {
        this.revokedAt = Objects.requireNonNull(revokedAt);
    }

    /** 초대로 가입을 마친 시각을 기록한다. 이후 같은 링크는 쓸 수 없다. */
    public void markUsed(LocalDateTime usedAt) {
        this.usedAt = Objects.requireNonNull(usedAt);
    }

    /** 만료 시각이 되는 순간부터 쓸 수 없다. */
    public boolean isExpiredAt(LocalDateTime now) {
        return !now.isBefore(expiresAt);
    }

    /**
     * 토큰 해시의 외부 변경을 방지한다.
     */
    public byte[] getTokenHash() {
        return tokenHash == null ? null : tokenHash.clone();
    }

    private byte[] copyTokenHash(byte[] tokenHash) {
        Objects.requireNonNull(tokenHash);

        if (tokenHash.length != 32) {
            throw new IllegalArgumentException("초대 토큰 해시는 32바이트여야 합니다.");
        }

        return tokenHash.clone();
    }

    public enum DeliveryStatus {
        PENDING,
        SENT,
        FAILED
    }
}
