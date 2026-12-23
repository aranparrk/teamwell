package com.teamwell.backend.followup;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.teamwell.backend.examsubmission.ExamSubmission;
import com.teamwell.backend.examsubmission.ExamSubmissionJudgment;
import com.teamwell.backend.examsubmission.ExamSubmissionJudgmentRepository;
import com.teamwell.backend.examsubmission.ExamSubmissionRepository;
import com.teamwell.backend.examsubmission.ExamSubmissionReview;
import com.teamwell.backend.examsubmission.ExamSubmissionReviewRepository;
import com.teamwell.backend.examsubmission.JudgmentCode;
import com.teamwell.backend.examsubmission.ReviewAction;
import com.teamwell.backend.examsubmission.ReviewStatus;
import org.springframework.stereotype.Component;

/**
 * 검진 건의 최신 결과지와 그 결과지의 판정·검수 상태를 모아 준다.
 * 상태는 DB에 저장하지 않는 계산 값이라(HEALTH 명세 2.1) 대시보드와 후보 목록이 같은 기준으로 읽도록 한 곳에 둔다.
 */
@Component
public class ExamResultStatusLoader {

    /** 최신 결과지 한 장과 그 판정, 가장 나중 검수 처리와 그 시각(검수 이력이 없으면 null). */
    public record LatestResult(ExamSubmission submission, List<JudgmentCode> judgments, ReviewAction lastAction,
            LocalDateTime lastReviewedAt) {

        public ReviewStatus reviewStatus() {
            return ReviewStatus.of(submission.getExtractionStatus(), lastAction);
        }
    }

    private final ExamSubmissionRepository submissionRepository;
    private final ExamSubmissionJudgmentRepository judgmentRepository;
    private final ExamSubmissionReviewRepository reviewRepository;

    public ExamResultStatusLoader(ExamSubmissionRepository submissionRepository,
            ExamSubmissionJudgmentRepository judgmentRepository,
            ExamSubmissionReviewRepository reviewRepository) {
        this.submissionRepository = submissionRepository;
        this.judgmentRepository = judgmentRepository;
        this.reviewRepository = reviewRepository;
    }

    /** 기업의 재직 직원 검진 건마다 가장 나중에 낸 결과지를 판정·검수 처리와 함께 가져온다. */
    public List<LatestResult> loadLatest(Long companyId, short examYear) {
        List<ExamSubmission> latest = submissionRepository.findLatestByCompanyAndYear(companyId, examYear);
        if (latest.isEmpty()) {
            return List.of();
        }
        List<Long> ids = latest.stream().map(ExamSubmission::getId).toList();
        Map<Long, List<JudgmentCode>> judgments = judgmentRepository.findByExamSubmissionIdInOrderByIdAsc(ids)
                .stream()
                .collect(Collectors.groupingBy(j -> j.getExamSubmission().getId(),
                        Collectors.mapping(ExamSubmissionJudgment::getJudgmentCode, Collectors.toList())));
        Map<Long, ExamSubmissionReview> lastReview = lastReviews(ids);
        return latest.stream()
                .map(s -> {
                    ExamSubmissionReview review = lastReview.get(s.getId());
                    return new LatestResult(s, judgments.getOrDefault(s.getId(), List.of()),
                            review == null ? null : review.getAction(),
                            review == null ? null : review.getReviewedAt());
                })
                .toList();
    }

    /** 결과지마다 상태를 계산한다. 없는 ID는 맵에 없다. */
    public Map<Long, ReviewStatus> reviewStatuses(Collection<Long> submissionIds) {
        if (submissionIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, ExamSubmissionReview> lastReview = lastReviews(submissionIds);
        Map<Long, ReviewStatus> statuses = new HashMap<>();
        for (ExamSubmission submission : submissionRepository.findAllById(submissionIds)) {
            ExamSubmissionReview review = lastReview.get(submission.getId());
            statuses.put(submission.getId(),
                    ReviewStatus.of(submission.getExtractionStatus(), review == null ? null : review.getAction()));
        }
        return statuses;
    }

    // 결과지마다 가장 나중 검수 이력. 이력이 없는 결과지는 맵에 없다.
    private Map<Long, ExamSubmissionReview> lastReviews(Collection<Long> submissionIds) {
        Map<Long, ExamSubmissionReview> last = new HashMap<>();
        for (ExamSubmissionReview review : reviewRepository.findByExamSubmissionIdInOrderByIdAsc(submissionIds)) {
            last.put(review.getExamSubmission().getId(), review);   // id 순이라 마지막 값이 남는다
        }
        return last;
    }
}
