package com.teamwell.backend.examsubmission;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExamResultItemRepository extends JpaRepository<ExamResultItem, Long> {

    List<ExamResultItem> findByExamSubmissionIdOrderByIdAsc(Long examSubmissionId);
}
