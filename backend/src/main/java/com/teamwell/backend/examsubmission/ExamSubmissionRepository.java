package com.teamwell.backend.examsubmission;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExamSubmissionRepository extends JpaRepository<ExamSubmission, Long> {

    /**
     * 기업의 재직 직원이 낸 결과지 중, 검진 건마다 가장 나중에 낸 한 장씩을 가져온다.
     * 같은 시각이면 id가 큰 쪽이 최신이다.
     */
    @Query("""
            SELECT s FROM ExamSubmission s
              JOIN FETCH s.examAssignment a
              JOIN FETCH a.employee e
            WHERE e.company.id = :companyId
              AND e.endedAt IS NULL
              AND a.examYear = :examYear
              AND NOT EXISTS (
                SELECT 1 FROM ExamSubmission newer
                WHERE newer.examAssignment = a
                  AND (newer.submittedAt > s.submittedAt
                       OR (newer.submittedAt = s.submittedAt AND newer.id > s.id)))
            """)
    List<ExamSubmission> findLatestByCompanyAndYear(@Param("companyId") Long companyId,
            @Param("examYear") short examYear);

    /** 같은 기업의 재직 직원 결과지 한 장. 없거나 다른 기업이거나 퇴사자면 비어 있다. */
    @Query("""
            SELECT s FROM ExamSubmission s
              JOIN FETCH s.examAssignment a
              JOIN FETCH a.employee e
            WHERE s.id = :submissionId
              AND e.company.id = :companyId
              AND e.endedAt IS NULL
            """)
    Optional<ExamSubmission> findInCompany(@Param("submissionId") Long submissionId,
            @Param("companyId") Long companyId);

    /** 검진 건에서 가장 나중에 낸 결과지. */
    Optional<ExamSubmission> findFirstByExamAssignmentIdOrderBySubmittedAtDescIdDesc(Long examAssignmentId);

    /** 검진 대상 목록의 각 할당에서 최신 결과지만 한 번에 조회합니다. */
    @Query("""
            SELECT s FROM ExamSubmission s
            WHERE s.examAssignment.id IN :assignmentIds
              AND NOT EXISTS (
                SELECT newer.id FROM ExamSubmission newer
                WHERE newer.examAssignment = s.examAssignment
                  AND (newer.submittedAt > s.submittedAt
                       OR (newer.submittedAt = s.submittedAt AND newer.id > s.id)))
            """)
    List<ExamSubmission> findLatestByAssignmentIds(@Param("assignmentIds") List<Long> assignmentIds);

    /** 검진 건의 제출 이력 중 파일명에 keyword가 들어간 것. 빈 문자열이면 전체다. */
    Page<ExamSubmission> findByExamAssignmentIdAndOriginalFilenameContaining(Long examAssignmentId, String keyword,
            Pageable pageable);

    /** 그 직원의 검진 건에 낸 결과지 한 장. 없거나 다른 사람 것이면 비어 있다. */
    Optional<ExamSubmission> findByIdAndExamAssignmentEmployeeId(Long id, Long employeeId);

    /** 취소되지 않은 사후관리 건의 ID. */
    @Query(value = """
            SELECT id FROM follow_up_cases
            WHERE exam_assignment_id = :assignmentId AND status <> 'CANCELED'
            LIMIT 1
            """, nativeQuery = true)
    Optional<Long> findActiveFollowUpCaseId(@Param("assignmentId") Long assignmentId);

    /** 가장 최근 반려 알림과 그 알림의 마지막 발송 결과(발송 시도가 없으면 null). */
    @Query(value = """
            SELECT n.id AS notificationId,
                   (SELECT d.delivery_status FROM notification_deliveries d
                     WHERE d.notification_id = n.id
                     ORDER BY d.attempted_at DESC, d.id DESC LIMIT 1) AS deliveryStatus
            FROM notifications n
            WHERE n.exam_assignment_id = :assignmentId AND n.notification_type = 'EXAM_REJECTED'
            ORDER BY n.id DESC
            LIMIT 1
            """, nativeQuery = true)
    Optional<RejectionNoticeRow> findLatestRejectionNotice(@Param("assignmentId") Long assignmentId);

    /** 반려 알림 조회 결과 한 줄. */
    interface RejectionNoticeRow {

        Long getNotificationId();

        String getDeliveryStatus();
    }
}
