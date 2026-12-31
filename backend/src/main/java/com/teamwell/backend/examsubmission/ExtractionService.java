package com.teamwell.backend.examsubmission;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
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

    /** 바로 세워 새로 저장한 PDF와 바꾸기 전 파일 위치. */
    private record Replacement(String oldKey, String newKey, int sizeBytes) {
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
        save(id, result, storeUpright(claimed, result));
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

    // 눕거나 뒤집힌 사진 PDF를 바로 세워 새 파일로 저장한다. 원래 파일은 DB가 저장된 뒤에 지운다.
    // 바꿀 것이 없거나 실패하면 null이고, 원래 파일을 그대로 둔 채 읽은 결과를 저장한다.
    private Replacement storeUpright(Claimed claimed, ExtractionResult result) {
        if (result.pageRotations() == null) {
            return null;
        }
        try {
            byte[] pdf = pdfStorage.load(claimed.pdfStorageKey()).getContentAsByteArray();
            return PhotoPdfConverter
                    .rotate(pdf, result.pageRotations(), MyExamSubmissionService.MAX_FILE_SIZE_BYTES)
                    .map(upright -> new Replacement(claimed.pdfStorageKey(),
                            pdfStorage.store(new ByteArrayResource(upright)), upright.length))
                    .orElse(null);
        } catch (IOException | RuntimeException e) {
            log.warn("결과지를 바로 세우지 못해 원래 파일을 둡니다. submissionId={}, 종류: {}",
                    claimed.id(), e.getClass().getSimpleName());
            return null;
        }
    }

    private void save(Long id, ExtractionResult result, Replacement replacement) {
        // 트랜잭션이 끝날 때 파일을 정리하도록 맡겼는지
        var cleanupHandled = new AtomicBoolean();
        try {
            transactionTemplate.executeWithoutResult(
                    status -> saveResult(id, result, replacement, cleanupHandled));
        } catch (RuntimeException e) {
            log.error("읽은 결과를 저장하지 못했습니다. submissionId={}, 종류: {}", id, e.getClass().getSimpleName());
            // 맡기기 전에 실패했으면 DB는 새 파일을 가리키지 않는다.
            if (replacement != null && !cleanupHandled.get()) {
                deletePdf(id, replacement.newKey());
            }
            transactionTemplate.executeWithoutResult(
                    status -> saveResult(id, ExtractionResult.failed(INTERNAL_ERROR), null, cleanupHandled));
        }
    }

    private void saveResult(Long id, ExtractionResult result, Replacement replacement,
            AtomicBoolean cleanupHandled) {
        ExamSubmission submission = submissionRepository.findById(id).orElseThrow();
        if (submission.getExtractionStatus() != ExtractionStatus.PROCESSING) {
            // 이 트랜잭션은 취소가 아니라 커밋되므로 새 파일을 여기서 지운다.
            if (replacement != null) {
                deletePdf(id, replacement.newKey());
            }
            return;
        }
        if (replacement != null) {
            replacePdf(submission, replacement);
            cleanupHandled.set(true);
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

    // 커밋되면 옛 파일을, 취소되면 새 파일을 지운다.
    private void replacePdf(ExamSubmission submission, Replacement replacement) {
        Long id = submission.getId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_UNKNOWN) {
                    // DB가 어느 파일을 가리키는지 몰라 둘 다 남긴다.
                    log.warn("저장 결과를 알 수 없어 PDF를 지우지 않았습니다. submissionId={}, storageKey={}, {}",
                            id, replacement.oldKey(), replacement.newKey());
                    return;
                }
                deletePdf(id, status == STATUS_COMMITTED ? replacement.oldKey() : replacement.newKey());
            }
        });
        submission.replacePdf(replacement.newKey(), replacement.sizeBytes());
    }

    // 지우지 못해도 읽은 결과는 그대로 둔다. 남은 파일은 사람이 지울 수 있게 위치를 적는다.
    private void deletePdf(Long id, String storageKey) {
        try {
            pdfStorage.delete(storageKey);
        } catch (RuntimeException e) {
            log.error("PDF를 지우지 못했습니다. submissionId={}, storageKey={}, 종류: {}",
                    id, storageKey, e.getClass().getSimpleName());
        }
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
