package com.teamwell.backend.examsubmission;

import java.time.LocalDateTime;

import com.teamwell.backend.account.Account;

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
 * 결과지 승인·반려·승인 취소 이력 한 줄(exam_submission_reviews). 한 번 쌓은 줄은 고치지 않는다.
 */
@Entity
@Table(name = "exam_submission_reviews")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExamSubmissionReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exam_submission_id", nullable = false)
    private ExamSubmission examSubmission;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reviewer_account_id", nullable = false)
    private Account reviewerAccount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReviewAction action;

    @Column(columnDefinition = "text")
    private String reason;

    // 보건 담당자가 못 읽은 검진일·판정을 직접 입력하고 승인한 줄이면 true
    @Column(name = "exam_info_manually_entered", nullable = false)
    private boolean examInfoManuallyEntered;

    @Column(name = "reviewed_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime reviewedAt;

    public ExamSubmissionReview(ExamSubmission examSubmission, Account reviewerAccount, ReviewAction action,
            String reason, boolean examInfoManuallyEntered) {
        this.examSubmission = examSubmission;
        this.reviewerAccount = reviewerAccount;
        this.action = action;
        this.reason = reason;
        this.examInfoManuallyEntered = examInfoManuallyEntered;
    }
}
