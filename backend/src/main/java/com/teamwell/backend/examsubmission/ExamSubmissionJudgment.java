package com.teamwell.backend.examsubmission;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 검진기관의 공식 판정 한 개(exam_submission_judgments). 결과지 한 장에 여러 판정이 있을 수 있다.
 */
@Entity
@Table(name = "exam_submission_judgments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExamSubmissionJudgment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exam_submission_id", nullable = false)
    private ExamSubmission examSubmission;

    @Enumerated(EnumType.STRING)
    @Column(name = "judgment_code", nullable = false)
    private JudgmentCode judgmentCode;

    public ExamSubmissionJudgment(ExamSubmission examSubmission, JudgmentCode judgmentCode) {
        this.examSubmission = examSubmission;
        this.judgmentCode = judgmentCode;
    }
}
