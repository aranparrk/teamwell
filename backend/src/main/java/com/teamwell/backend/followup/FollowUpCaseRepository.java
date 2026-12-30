package com.teamwell.backend.followup;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FollowUpCaseRepository extends JpaRepository<FollowUpCase, Long> {

    /** 검진 건에 취소되지 않은 사후관리 건이 이미 있는지. */
    boolean existsByExamAssignmentIdAndStatusNot(Long examAssignmentId, FollowUpStatus status);

    /** 주어진 검진 건 중 취소되지 않은 사후관리 건이 있는 검진 건의 ID. 후보에서 빼는 데 쓴다. */
    @Query("""
            SELECT c.examAssignment.id FROM FollowUpCase c
            WHERE c.status <> com.teamwell.backend.followup.FollowUpStatus.CANCELED
              AND c.examAssignment.id IN :assignmentIds
            """)
    List<Long> findActiveAssignmentIds(@Param("assignmentIds") Collection<Long> assignmentIds);

    /** 기업의 재직 직원 사후관리 건을 검진 연도로 모두 가져온다(취소 건 포함). */
    @Query("""
            SELECT c FROM FollowUpCase c
              JOIN FETCH c.employee e
              JOIN FETCH c.examAssignment a
              JOIN FETCH c.examSubmission
            WHERE e.company.id = :companyId
              AND e.endedAt IS NULL
              AND a.examYear = :examYear
            """)
    List<FollowUpCase> findByCompanyAndYear(@Param("companyId") Long companyId,
            @Param("examYear") short examYear);

    /**
     * {@link #findInCompany}와 같은 건을 행 잠금(SELECT ... FOR UPDATE)으로 읽는다. 같은 건에 안내를 동시에 보내도
     * 한 요청씩 차례로 처리되고, 나중 요청은 앞 요청이 바꾼 최신 상태를 본다(API-HEALTH-015).
     * 잠금이 다른 표의 행까지 번지지 않게 기업·재직 조건은 서브쿼리로 건다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT c FROM FollowUpCase c
            WHERE c.id = :caseId
              AND c.employee.id IN (
                SELECT e.id FROM Employee e WHERE e.company.id = :companyId AND e.endedAt IS NULL)
            """)
    Optional<FollowUpCase> findInCompanyForUpdate(@Param("caseId") Long caseId, @Param("companyId") Long companyId);

    /** 퇴사할 직원의 안내 전·진행 중 사후관리 건을 잠그고 가져온다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM FollowUpCase c WHERE c.employee.id = :employeeId "
            + "AND c.status IN (com.teamwell.backend.followup.FollowUpStatus.PENDING, "
            + "com.teamwell.backend.followup.FollowUpStatus.IN_PROGRESS) ORDER BY c.id")
    List<FollowUpCase> findPendingOrInProgressByEmployeeIdForUpdate(@Param("employeeId") Long employeeId);

    /** 같은 기업의 재직 직원 사후관리 건 한 개. 없거나 다른 기업이거나 퇴사자면 비어 있다. */
    @Query("""
            SELECT c FROM FollowUpCase c
              JOIN FETCH c.employee e
              JOIN FETCH c.examAssignment a
              JOIN FETCH c.examSubmission
            WHERE c.id = :caseId
              AND e.company.id = :companyId
              AND e.endedAt IS NULL
            """)
    Optional<FollowUpCase> findInCompany(@Param("caseId") Long caseId, @Param("companyId") Long companyId);
}
