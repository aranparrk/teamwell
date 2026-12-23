package com.teamwell.backend.account;

import java.io.Serializable;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 약관 동의 기록 한 건(account_term_consents). 계정·약관 종류·버전을 합친 값이 기본 키다.
 */
@Entity
@Table(name = "account_term_consents")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AccountTermConsent {

    @EmbeddedId
    private Key id;

    // 화면이 보낸 시각이 아니라 서버가 기록한 시각이다.
    @Column(name = "agreed_at", nullable = false)
    private LocalDateTime agreedAt;

    public static AccountTermConsent create(Long accountId, String termCode, String termVersion,
            LocalDateTime agreedAt) {
        AccountTermConsent consent = new AccountTermConsent();
        consent.id = new Key(accountId, termCode, termVersion);
        consent.agreedAt = agreedAt;
        return consent;
    }

    @Embeddable
    public record Key(
            @Column(name = "account_id") Long accountId,
            @Column(name = "term_code", length = 50) String termCode,
            @Column(name = "term_version", length = 30) String termVersion) implements Serializable {
    }
}
