package com.teamwell.backend.examsubmission;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExamSubmissionJudgmentRepository extends JpaRepository<ExamSubmissionJudgment, Long> {

    /** 결과지 여러 장의 판정을 한 번에 가져온다(목록의 반복 조회를 피한다). */
    List<ExamSubmissionJudgment> findByExamSubmissionIdInOrderByIdAsc(Collection<Long> examSubmissionIds);
}
