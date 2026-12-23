package com.teamwell.backend.followupdraft;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FollowUpDraftRepository extends JpaRepository<FollowUpDraft, Long> {

    /** 같은 기업의 재직 직원 초안 한 개. 없거나 다른 기업이거나 퇴사자면 비어 있다. */
    @Query("""
            SELECT d FROM FollowUpDraft d
              JOIN FETCH d.followUpCase c
              JOIN FETCH c.employee e
              JOIN FETCH c.examSubmission
              LEFT JOIN FETCH d.reviewedBy
            WHERE d.id = :draftId
              AND e.company.id = :companyId
              AND e.endedAt IS NULL
            """)
    Optional<FollowUpDraft> findInCompany(@Param("draftId") Long draftId, @Param("companyId") Long companyId);
}
