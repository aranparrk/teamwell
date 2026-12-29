package com.teamwell.backend.examsubmission;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 제출된 결과지를 AI 서비스로 읽어 저장한다. 읽기에 성공하든 실패하든 결과지는 "확인 대기"로 넘어간다.
 * <p>
 * 집기 → AI 호출 → 저장을 서로 다른 트랜잭션으로 나눈다. AI 응답을 기다리는 동안 DB 연결을 붙잡고 있지 않기 위해서다.
 * 결과지 내용이 섞일 수 있어 예외 메시지는 로그에 남기지 않고 종류만 남긴다(COM-08).
 */
@Service
public class ExtractionService {

    private static final Logger log = LoggerFactory.getLogger(ExtractionService.class);

    static final String AI_UNAVAILABLE = "AI_UNAVAILABLE";
    static final String INTERNAL_ERROR = "INTERNAL_ERROR";
    static final String NAME_NOT_FOUND = "NAME_NOT_FOUND";
    static final String NAME_MISMATCH = "NAME_MISMATCH";

    private static final int BATCH_SIZE = 5;
    /** AI 서비스에 연결되지 않을 때 제출 뒤 이 시간까지만 다시 시도한다. */
    private static final Duration RETRY_WINDOW = Duration.ofMinutes(10);

    private final ExamSubmissionRepository submissionRepository;
    private final ExamSubmissionJudgmentRepository judgmentRepository;
    private final ExamResultItemRepository resultItemRepository;
    private final PdfStorage pdfStorage;
    private final ExtractionClient extractionClient;
    private final TransactionTemplate transactionTemplate;

    public ExtractionService(ExamSubmissionRepository submissionRepository,
            ExamSubmissionJudgmentRepository judgmentRepository, ExamResultItemRepository resultItemRepository,
            PdfStorage pdfStorage, ExtractionClient extractionClient, TransactionTemplate transactionTemplate) {
        this.submissionRepository = submissionRepository;
        this.judgmentRepository = judgmentRepository;
        this.resultItemRepository = resultItemRepository;
        this.pdfStorage = pdfStorage;
        this.extractionClient = extractionClient;
        this.transactionTemplate = transactionTemplate;
    }

    /** 집은 결과지에서 읽기에 필요한 값. */
    private record Claimed(Long id, String pdfStorageKey, LocalDateTime submittedAt) {
    }

    /** 서버가 꺼지면서 읽다가 멈춘 결과지를 다시 대기로 돌린다. 읽는 중인 다른 작업이 없을 때만 부른다. */
    public void requeueInterrupted() {
        int count = transactionTemplate.execute(status -> submissionRepository
                .changeAllExtractionStatus(ExtractionStatus.PROCESSING, ExtractionStatus.PENDING));
        if (count > 0) {
            log.info("읽다가 멈춘 결과지 {}건을 다시 대기로 돌렸습니다.", count);
        }
    }

    /** 기다리는 결과지를 오래된 순으로 몇 건 읽는다. */
    public void processPending() {
        process(submissionRepository.findIdsByExtractionStatus(ExtractionStatus.PENDING, Limit.of(BATCH_SIZE)));
    }

    /** 주어진 결과지를 차례로 읽는다. 한 건이 실패해도 다음 건은 계속한다. */
    void process(List<Long> submissionIds) {
        for (Long id : submissionIds) {
            try {
                processOne(id);
            } catch (RuntimeException e) {
                log.error("결과지 읽기를 끝내지 못했습니다. submissionId={}, 종류: {}", id, e.getClass().getSimpleName());
            }
        }
    }

    private void processOne(Long id) {
        Claimed claimed = transactionTemplate.execute(status -> claim(id));
        if (claimed == null) {
            return;
        }
        ExtractionResult result;
        try {
            result = read(claimed);
        } catch (ExtractionUnavailableException e) {
            if (claimed.submittedAt().isAfter(LocalDateTime.now(ZoneOffset.UTC).minus(RETRY_WINDOW))) {
                transactionTemplate.executeWithoutResult(status -> submissionRepository
                        .changeExtractionStatus(id, ExtractionStatus.PROCESSING, ExtractionStatus.PENDING));
                return;
            }
            log.warn("AI 서비스에 연결하지 못해 결과지를 읽지 않고 확인 대기로 넘깁니다. submissionId={}", id);
            result = ExtractionResult.failed(AI_UNAVAILABLE);
        }
        save(id, result);
    }

    // 이미 다른 작업이 집었거나 끝난 결과지면 null
    private Claimed claim(Long id) {
        if (submissionRepository.changeExtractionStatus(id, ExtractionStatus.PENDING,
                ExtractionStatus.PROCESSING) == 0) {
            return null;
        }
        ExamSubmission submission = submissionRepository.findById(id).orElseThrow();
        return new Claimed(id, submission.getPdfStorageKey(), submission.getSubmittedAt());
    }

    private ExtractionResult read(Claimed claimed) {
        try {
            byte[] pdf = pdfStorage.load(claimed.pdfStorageKey()).getContentAsByteArray();
            ExtractionResult result = extractionClient.extract(pdf);
            if (isValid(result)) {
                return result;
            }
            log.error("AI 서비스의 응답이 약속한 모양이 아닙니다. submissionId={}", claimed.id());
        } catch (ExtractionUnavailableException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            log.error("결과지를 읽지 못했습니다. submissionId={}, 종류: {}", claimed.id(), e.getClass().getSimpleName());
        }
        return ExtractionResult.failed(INTERNAL_ERROR);
    }

    private boolean isValid(ExtractionResult result) {
        if (result == null || result.status() == null) {
            return false;
        }
        return switch (result.status()) {
            case SUCCEEDED -> result.judgments() != null && result.items() != null;
            case FAILED -> result.errorCode() != null;
            case PENDING, PROCESSING -> false;
        };
    }

    private void save(Long id, ExtractionResult result) {
        try {
            transactionTemplate.executeWithoutResult(status -> saveResult(id, result));
        } catch (RuntimeException e) {
            log.error("읽은 결과를 저장하지 못했습니다. submissionId={}, 종류: {}", id, e.getClass().getSimpleName());
            transactionTemplate.executeWithoutResult(
                    status -> saveResult(id, ExtractionResult.failed(INTERNAL_ERROR)));
        }
    }

    private void saveResult(Long id, ExtractionResult result) {
        ExamSubmission submission = submissionRepository.findById(id).orElseThrow();
        if (submission.getExtractionStatus() != ExtractionStatus.PROCESSING) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (result.status() == ExtractionStatus.FAILED) {
            submission.failExtraction(result.errorCode(), now);
            return;
        }
        String nameCheckCode = checkName(result.name(),
                submission.getExamAssignment().getEmployee().getName());
        submission.succeedExtraction(result.examinedOn(), result.overallFinding(), nameCheckCode, now);
        judgmentRepository.saveAll(result.judgments().stream().distinct()
                .map(code -> new ExamSubmissionJudgment(submission, code)).toList());
        resultItemRepository.saveAll(result.items().stream()
                .map(item -> new ExamResultItem(submission, item)).toList());
    }

    // 읽은 이름은 비교에만 쓰고 저장하지 않는다. 띄어쓰기는 무시한다. 달라도 자동으로 반려하지 않는다.
    private String checkName(String readName, String employeeName) {
        if (readName == null || readName.isBlank()) {
            return NAME_NOT_FOUND;
        }
        return withoutSpaces(readName).equals(withoutSpaces(employeeName)) ? null : NAME_MISMATCH;
    }

    private static String withoutSpaces(String value) {
        return value.replaceAll("(?U)\\s", "");
    }
}
