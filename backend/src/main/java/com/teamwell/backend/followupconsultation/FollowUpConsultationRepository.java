package com.teamwell.backend.followupconsultation;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface FollowUpConsultationRepository extends JpaRepository<FollowUpConsultation, Long> {

    /**
     * 같은 기업 재직 직원의 상담 한 건을 행 잠금(SELECT ... FOR UPDATE)으로 읽는다.
     * 완료와 취소가 동시에 들어와도 나중 요청은 앞 요청이 바꾼 상태를 본다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT c FROM FollowUpConsultation c
            WHERE c.id = :consultationId
              AND c.followUpCaseId IN (
                SELECT f.id FROM FollowUpCase f
                WHERE f.employee.company.id = :companyId AND f.employee.endedAt IS NULL)
            """)
    Optional<FollowUpConsultation> findInCompanyForUpdate(@Param("consultationId") Long consultationId,
            @Param("companyId") Long companyId);
}
