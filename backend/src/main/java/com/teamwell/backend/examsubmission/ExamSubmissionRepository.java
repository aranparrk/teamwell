package com.teamwell.backend.examsubmission;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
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

    /**
     * 직원 한 명의 결과지 중 가장 나중 검수 처리가 승인인 것. 승인이 취소되면 빠진다.
     * examYear가 null이거나 keyword(종합 소견 검색어)가 빈 문자열이면 그 조건은 걸지 않는다.
     */
    @EntityGraph(attributePaths = "examAssignment")
    @Query("""
            SELECT s FROM ExamSubmission s
            WHERE s.examAssignment.employee.id = :employeeId
              AND (:examYear IS NULL OR s.examAssignment.examYear = :examYear)
              AND (:keyword = '' OR LOCATE(:keyword, s.overallFinding) > 0)
              AND EXISTS (
                SELECT 1 FROM ExamSubmissionReview r
                WHERE r.examSubmission = s
                  AND r.action = com.teamwell.backend.examsubmission.ReviewAction.APPROVED
                  AND NOT EXISTS (
                    SELECT 1 FROM ExamSubmissionReview newer
                    WHERE newer.examSubmission = s AND newer.id > r.id))
            """)
    Page<ExamSubmission> findApprovedByEmployee(@Param("employeeId") Long employeeId,
            @Param("examYear") Short examYear, @Param("keyword") String keyword, Pageable pageable);

    /**
     * 그 직원들(본인의 이전 소속)의 결과지 중 가장 나중 검수 처리가 승인인 것. 승인이 취소되면 빠진다.
     * keyword(회사명 검색어)가 빈 문자열이면 그 조건은 걸지 않는다.
     */
    @EntityGraph(attributePaths = "examAssignment.employee.company")
    @Query("""
            SELECT s FROM ExamSubmission s
            WHERE s.examAssignment.employee.id IN :employeeIds
              AND (:keyword = '' OR LOCATE(:keyword, s.examAssignment.employee.company.name) > 0)
              AND EXISTS (
                SELECT 1 FROM ExamSubmissionReview r
                WHERE r.examSubmission = s
                  AND r.action = com.teamwell.backend.examsubmission.ReviewAction.APPROVED
                  AND NOT EXISTS (
                    SELECT 1 FROM ExamSubmissionReview newer
                    WHERE newer.examSubmission = s AND newer.id > r.id))
            """)
    Page<ExamSubmission> findApprovedByEmployees(@Param("employeeIds") Collection<Long> employeeIds,
            @Param("keyword") String keyword, Pageable pageable);

    /** 그 직원들(본인의 현재·이전 소속)의 결과지 한 장. 승인 상태가 아니거나 다른 사람 것이면 비어 있다. */
    @EntityGraph(attributePaths = "examAssignment.employee")
    @Query("""
            SELECT s FROM ExamSubmission s
            WHERE s.id = :submissionId
              AND s.examAssignment.employee.id IN :employeeIds
              AND EXISTS (
                SELECT 1 FROM ExamSubmissionReview r
                WHERE r.examSubmission = s
                  AND r.action = com.teamwell.backend.examsubmission.ReviewAction.APPROVED
                  AND NOT EXISTS (
                    SELECT 1 FROM ExamSubmissionReview newer
                    WHERE newer.examSubmission = s AND newer.id > r.id))
            """)
    Optional<ExamSubmission> findApprovedByIdAndEmployees(@Param("submissionId") Long submissionId,
            @Param("employeeIds") Collection<Long> employeeIds);

    /** 계정이 이전에 연결돼 있던 직원 ID(이전 직장·퇴사 후 재입사 전). 없으면 빈 목록이다. */
    @Query(value = "SELECT employee_id FROM employee_affiliation_history WHERE account_id = :accountId",
            nativeQuery = true)
    List<Long> findPreviousEmployeeIds(@Param("accountId") Long accountId);

    /** 계정의 이전 소속과 끝난 시각(UTC). 없으면 빈 목록이다. */
    @Query(value = """
            SELECT employee_id AS employeeId, ended_at AS endedAt
            FROM employee_affiliation_history
            WHERE account_id = :accountId
            """, nativeQuery = true)
    List<PreviousAffiliationRow> findPreviousAffiliations(@Param("accountId") Long accountId);

    /** 그 추출 단계에 있는 결과지의 ID. 오래된 순이다. */
    @Query("SELECT s.id FROM ExamSubmission s WHERE s.extractionStatus = :status ORDER BY s.submittedAt, s.id")
    List<Long> findIdsByExtractionStatus(@Param("status") ExtractionStatus status, Limit limit);

    /**
     * 결과지가 아직 from 단계일 때만 to로 바꾼다. 같은 결과지를 두 작업이 함께 집지 못하게 한다.
     *
     * @return 바꿨으면 1, 이미 다른 단계면 0
     */
    @Modifying
    @Query("UPDATE ExamSubmission s SET s.extractionStatus = :to WHERE s.id = :id AND s.extractionStatus = :from")
    int changeExtractionStatus(@Param("id") Long id, @Param("from") ExtractionStatus from,
            @Param("to") ExtractionStatus to);

    /** from 단계의 결과지를 모두 to로 바꾸고 바꾼 건수를 돌려준다. */
    @Modifying
    @Query("UPDATE ExamSubmission s SET s.extractionStatus = :to WHERE s.extractionStatus = :from")
    int changeAllExtractionStatus(@Param("from") ExtractionStatus from, @Param("to") ExtractionStatus to);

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

    /** 이전 소속 조회 결과 한 줄. */
    interface PreviousAffiliationRow {

        Long getEmployeeId();

        LocalDateTime getEndedAt();
    }
}
