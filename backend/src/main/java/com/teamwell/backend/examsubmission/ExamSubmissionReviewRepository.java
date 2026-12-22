package com.teamwell.backend.examsubmission;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExamSubmissionReviewRepository extends JpaRepository<ExamSubmissionReview, Long> {

    /** 결과지 여러 장의 검수 이력을 오래된 순으로 가져온다. 목록에서 마지막 처리만 볼 때 쓴다. */
    List<ExamSubmissionReview> findByExamSubmissionIdInOrderByIdAsc(Collection<Long> examSubmissionIds);

    /** 결과지 한 장의 가장 나중 검수 처리. 이력이 없으면 비어 있다. */
    Optional<ExamSubmissionReview> findFirstByExamSubmissionIdOrderByIdDesc(Long examSubmissionId);

    /** 결과지 한 장의 검수 이력을 처리한 사람 이름과 함께 오래된 순으로 가져온다. */
    @Query("""
            SELECT r FROM ExamSubmissionReview r
              JOIN FETCH r.reviewerAccount a
              LEFT JOIN FETCH a.employee
            WHERE r.examSubmission.id = :submissionId
            ORDER BY r.id ASC
            """)
    List<ExamSubmissionReview> findHistory(@Param("submissionId") Long submissionId);
}
