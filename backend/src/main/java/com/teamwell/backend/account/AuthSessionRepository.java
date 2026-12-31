package com.teamwell.backend.account;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public interface AuthSessionRepository extends JpaRepository<AuthSession, Long> {

    Optional<AuthSession> findByTokenHash(byte[] tokenHash);

    /**
     * 토큰 갱신용 조회. 찾은 행을 트랜잭션이 끝날 때까지 잠근다(SELECT ... FOR UPDATE).
     * <p>
     * 같은 토큰으로 갱신이 동시에 두 번 오면 두 번째 요청은 첫 번째가 끝날 때까지 기다린다.
     * 첫 번째가 해시를 바꾼 뒤라 두 번째는 행을 찾지 못하고 401이 된다(한 번만 성공).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM AuthSession s WHERE s.tokenHash = :tokenHash")
    Optional<AuthSession> findByTokenHashForUpdate(byte[] tokenHash);

    /** 이 계정의 로그인 세션을 모두 폐기한다. 이미 폐기된 세션은 처음 시각을 유지한다. */
    @Modifying
    @Query("UPDATE AuthSession s SET s.revokedAt = :now WHERE s.account.id = :accountId AND s.revokedAt IS NULL")
    void revokeAllByAccountId(Long accountId, LocalDateTime now);

    /** 지금 쓰는 세션만 남기고 이 계정의 다른 로그인 세션을 모두 폐기한다. */
    @Modifying
    @Query("""
            UPDATE AuthSession s SET s.revokedAt = :now
            WHERE s.account.id = :accountId AND s.id <> :currentSessionId AND s.revokedAt IS NULL
            """)
    void revokeOthersByAccountId(Long accountId, Long currentSessionId, LocalDateTime now);
}
