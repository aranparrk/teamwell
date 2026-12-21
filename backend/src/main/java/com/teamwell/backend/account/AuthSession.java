package com.teamwell.backend.account;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * 로그인 세션(auth_sessions). Refresh Token 하나당 한 행이다.
 * 토큰 원문은 저장하지 않고 해시(32바이트)만 저장한다.
 */
@Entity
@Table(name = "auth_sessions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuthSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    // DB 칸이 BINARY(32)라 JDBC 타입을 BINARY로 맞춘다.
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "token_hash", nullable = false, length = 32)
    private byte[] tokenHash;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "revoked_at")
    private LocalDateTime revokedAt;

    /**
     * 로그인 성공 시 새 세션을 만든다.
     *
     * @param account   로그인한 계정
     * @param tokenHash Refresh Token 원문의 SHA-256 해시(32바이트)
     * @param expiresAt 절대 만료 시각(로그인 시점 + 설정값). 회전해도 바뀌지 않는다.
     */
    public static AuthSession create(Account account, byte[] tokenHash, LocalDateTime expiresAt) {
        AuthSession session = new AuthSession();   // ← 클래스 안이라 protected 생성자를 쓸 수 있다
        session.account = account;
        session.tokenHash = tokenHash;
        session.expiresAt = expiresAt;
        return session;
    }

    /** 토큰 갱신 시 같은 행의 해시만 새 토큰으로 바꾼다. 이전 토큰은 더 이상 찾히지 않는다. */
    public void rotate(byte[] newTokenHash) {
        this.tokenHash = newTokenHash;   // ← expiresAt은 일부러 그대로 둔다(8시간 고정)
    }

    /** 로그아웃·권한 변경·퇴사 시 세션을 폐기한다. 이미 폐기된 세션은 처음 시각을 유지한다. */
    public void revoke(LocalDateTime now) {
        if (this.revokedAt == null) {
            this.revokedAt = now;
        }
    }

    /** 폐기되지 않았고 만료 전이면 쓸 수 있는 세션이다. */
    public boolean isActive(LocalDateTime now) {
        return revokedAt == null && now.isBefore(expiresAt);
    }
}
