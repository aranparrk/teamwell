package com.teamwell.backend.account;

import java.time.LocalDateTime;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface AuthVerificationRepository extends JpaRepository<AuthVerification, Long> {

    /** 이 임직원이 같은 이유로 가장 최근에 시작한 인증을 찾는다. */
    Optional<AuthVerification> findFirstByEmployeeIdAndPurposeOrderByIdDesc(
            Long employeeId, VerificationPurpose purpose);

    /** 이 계정이 같은 이유로 시작하고 아직 쓰지 않은 인증을 모두 폐기한다. */
    @Modifying
    @Query("""
            UPDATE AuthVerification v SET v.revokedAt = :now
            WHERE v.account.id = :accountId AND v.purpose = :purpose AND v.usedAt IS NULL AND v.revokedAt IS NULL
            """)
    void revokeUnused(Long accountId, VerificationPurpose purpose, LocalDateTime now);

    /** 증표로 인증 한 건을 찾고 트랜잭션이 끝날 때까지 잠근다. 틀린 횟수를 빠짐없이 세고 한 번만 쓰이게 한다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM AuthVerification v WHERE v.tokenHash = :tokenHash")
    Optional<AuthVerification> findByTokenHashForUpdate(byte[] tokenHash);

    /** 발송 시각 칸만 바꾼다. 문자를 보내는 사이 다른 요청이 바꾼 값(폐기 시각 등)을 덮어쓰지 않으려고 쓴다. */
    @Modifying
    @Query("UPDATE AuthVerification v SET v.lastSentAt = :sentAt WHERE v.id = :id")
    void updateLastSentAt(Long id, LocalDateTime sentAt);
}
