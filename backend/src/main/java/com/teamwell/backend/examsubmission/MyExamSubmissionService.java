package com.teamwell.backend.examsubmission;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.examassignment.ExamAssignmentRepository;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.InputStreamSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/**
 * 임직원 본인의 결과지 제출·재제출과 제출 이력·상태 조회(API-EMP-005~007).
 * 누구의 검진 건인지는 요청 값이 아니라 로그인한 계정으로 정한다(BE-23).
 */
@Service
public class MyExamSubmissionService {

    /** 파일 크기 상한 10MB. DB의 chk_exam_submissions_file_size와 같다. 사진 한 장의 상한도 같다. */
    static final long MAX_FILE_SIZE_BYTES = 10_485_760;
    static final int MAX_PHOTO_COUNT = 10;
    static final long MAX_PHOTO_TOTAL_BYTES = 52_428_800;

    private static final Logger log = LoggerFactory.getLogger(MyExamSubmissionService.class);

    private static final byte[] PDF_SIGNATURE = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final int MAX_FILENAME_LENGTH = 255;
    private static final String FALLBACK_FILENAME = "result.pdf";
    // 서버는 UTC로 돌아서, 한국의 "오늘"을 기준으로 봐야 오전에 낸 당일 검진일이 미래로 막히지 않는다.
    private static final ZoneId SERVICE_ZONE = ZoneId.of("Asia/Seoul");

    private final AccountRepository accountRepository;
    private final ExamAssignmentRepository examAssignmentRepository;
    private final ExamSubmissionRepository submissionRepository;
    private final ExamSubmissionReviewRepository reviewRepository;
    private final PdfStorage pdfStorage;
    private final PhotoPdfConverter photoPdfConverter;
    private final String currentConsentPolicyVersion;
    private final boolean photoSubmissionEnabled;

    @PersistenceContext
    private EntityManager entityManager;

    public MyExamSubmissionService(AccountRepository accountRepository,
            ExamAssignmentRepository examAssignmentRepository,
            ExamSubmissionRepository submissionRepository,
            ExamSubmissionReviewRepository reviewRepository,
            PdfStorage pdfStorage,
            PhotoPdfConverter photoPdfConverter,
            @Value("${teamwell.exam-submission.consent-policy-version}") String currentConsentPolicyVersion,
            @Value("${teamwell.exam-submission.photo-enabled}") boolean photoSubmissionEnabled) {
        this.accountRepository = accountRepository;
        this.examAssignmentRepository = examAssignmentRepository;
        this.submissionRepository = submissionRepository;
        this.reviewRepository = reviewRepository;
        this.pdfStorage = pdfStorage;
        this.photoPdfConverter = photoPdfConverter;
        this.currentConsentPolicyVersion = currentConsentPolicyVersion;
        this.photoSubmissionEnabled = photoSubmissionEnabled;
    }

    /**
     * 제출 내용. 동의 여부(consentAgreed=true)는 컨트롤러에서 이미 검사했다.
     * file(PDF)과 photos(사진)는 둘 중 하나만 있어야 하고, 안 보낸 쪽과 examinedOn은 null이다.
     */
    public record SubmitCommand(MultipartFile file, List<MultipartFile> photos, LocalDate examinedOn,
            String consentPolicyVersion) {
    }

    /**
     * 결과지를 새 제출로 저장한다. 재제출도 새 행으로 쌓고 이전 제출과 수검 상태는 바꾸지 않는다.
     * 파일은 모든 검사를 통과한 뒤에만 저장하고, DB 저장이 취소되면 지운다.
     * <p>
     * READ_COMMITTED인 이유: MySQL 기본값(REPEATABLE READ)에서는 잠금을 기다린 뒤에도 기다리기 전의 데이터를 읽어,
     * 앞 요청이 방금 낸 결과지를 못 보고 두 번 제출된다.
     *
     * @throws BusinessException AUTH_REQUIRED, FORBIDDEN, CONSENT_VERSION_MISMATCH, VALIDATION_FAILED,
     *         FILE_TOO_LARGE, UNSUPPORTED_MEDIA_TYPE, RESOURCE_NOT_FOUND, INVALID_STATE, SERVICE_UNAVAILABLE
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public MyExamSubmissionResponse submit(AuthenticatedAccount principal, Long assignmentId,
            SubmitCommand command) {
        Account account = currentEmployeeAccount(principal);
        if (!currentConsentPolicyVersion.equals(command.consentPolicyVersion())) {
            throw new BusinessException(ErrorCode.CONSENT_VERSION_MISMATCH);
        }
        checkExaminedOn(command.examinedOn());
        boolean fromPhotos = command.photos() != null && !command.photos().isEmpty();
        if (fromPhotos == (command.file() != null)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    fromPhotos ? "PDF 파일과 사진 중 하나만 올려 주세요." : "PDF 파일을 선택해 주세요.");
        }
        if (fromPhotos) {
            checkPhotos(command.photos());
        } else {
            checkFile(command.file());
        }

        ExamAssignment assignment = examAssignmentRepository
                .findMineForUpdate(assignmentId, account.getEmployee().getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        checkCanSubmit(assignmentId);

        // 변환은 낼 수 있는 상태인지 확인한 뒤에 한다. 사진 원본은 저장하지 않는다.
        InputStreamSource content = command.file();
        String filename;
        long size;
        if (fromPhotos) {
            byte[] merged = photoPdfConverter.convert(command.photos(), MAX_FILE_SIZE_BYTES);
            content = new ByteArrayResource(merged);
            filename = "결과지_사진_" + command.photos().size() + "장.pdf";
            size = merged.length;
        } else {
            filename = toFilename(command.file().getOriginalFilename());
            size = command.file().getSize();
        }
        String storageKey = store(content);
        deleteFileOnRollback(storageKey);

        var pdf = new ExamSubmission.StoredPdf(storageKey, filename, Math.toIntExact(size));
        ExamSubmission submission = submissionRepository.saveAndFlush(new ExamSubmission(assignment, account, pdf,
                command.examinedOn(), currentConsentPolicyVersion, LocalDateTime.now(ZoneOffset.UTC)));
        // submitted_at은 DB가 채우는 값이라 저장 뒤에 다시 읽어 온다.
        entityManager.refresh(submission);
        // 글자 읽기는 여기서 요청하지 않는다. ExtractionScheduler가 PENDING인 결과지를 주기적으로 찾아 읽는다.
        return MyExamSubmissionResponse.from(submission);
    }

    /** 제출 이력 조건. keyword가 null이면 조건 없음이다. */
    public record HistoryCondition(String keyword, int page, int size, String sort) {
    }

    /**
     * 본인 검진 건의 제출 이력(API-EMP-006). 제출이 없으면 빈 목록을 준다.
     *
     * @throws BusinessException AUTH_REQUIRED, FORBIDDEN, RESOURCE_NOT_FOUND(없거나 다른 사람의 일정)
     */
    @Transactional(readOnly = true)
    public MyExamSubmissionPageResponse getHistory(AuthenticatedAccount principal, Long assignmentId,
            HistoryCondition condition) {
        Long employeeId = currentEmployeeAccount(principal).getEmployee().getId();
        examAssignmentRepository.findByIdAndEmployeeId(assignmentId, employeeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));

        String keyword = condition.keyword() == null ? "" : condition.keyword().strip();
        Page<ExamSubmission> found = submissionRepository.findByExamAssignmentIdAndOriginalFilenameContaining(
                assignmentId, keyword, PageRequest.of(condition.page(), condition.size(), toSort(condition.sort())));
        Map<Long, ReviewAction> lastActions = latestActions(found.getContent());
        return new MyExamSubmissionPageResponse(
                found.getContent().stream()
                        .map(s -> MyExamSubmissionListItemResponse.from(s, lastActions.get(s.getId())))
                        .toList(),
                condition.page(), condition.size(), found.getTotalElements(), found.getTotalPages());
    }

    /**
     * 본인 제출 한 건의 추출·검수 상태(API-EMP-007).
     *
     * @throws BusinessException AUTH_REQUIRED, FORBIDDEN, RESOURCE_NOT_FOUND(없거나 다른 사람의 제출)
     */
    @Transactional(readOnly = true)
    public MyExamSubmissionStatusResponse getStatus(AuthenticatedAccount principal, Long submissionId) {
        Long employeeId = currentEmployeeAccount(principal).getEmployee().getId();
        ExamSubmission submission = submissionRepository.findByIdAndExamAssignmentEmployeeId(submissionId, employeeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        return MyExamSubmissionStatusResponse.from(submission,
                reviewRepository.findFirstByExamSubmissionIdOrderByIdDesc(submissionId).orElse(null));
    }

    // 이력이 오래된 순이라 같은 제출은 뒤의 값이 남는다.
    private Map<Long, ReviewAction> latestActions(List<ExamSubmission> submissions) {
        List<Long> ids = submissions.stream().map(ExamSubmission::getId).toList();
        Map<Long, ReviewAction> actions = new HashMap<>();
        reviewRepository.findByExamSubmissionIdInOrderByIdAsc(ids)
                .forEach(review -> actions.put(review.getExamSubmission().getId(), review.getAction()));
        return actions;
    }

    // sort 예: "submittedAt,desc". 허용 값은 컨트롤러에서 이미 검사했다. 같은 시각이면 id로 순서를 정한다.
    private Sort toSort(String sort) {
        String[] parts = sort.split(",");
        Sort.Direction direction = parts.length > 1 ? Sort.Direction.fromString(parts[1]) : Sort.Direction.DESC;
        return Sort.by(direction, "submittedAt", "id");
    }

    // 역할은 보지 않는다. 인사·보건 담당자도 소속 임직원으로서 본인 결과지를 낸다.
    private Account currentEmployeeAccount(AuthenticatedAccount principal) {
        Account account = accountRepository.findById(principal.accountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
        Employee employee = account.getEmployee();
        if (employee == null || !employee.isActive()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return account;
    }

    private void checkExaminedOn(LocalDate examinedOn) {
        if (examinedOn != null && examinedOn.isAfter(LocalDate.now(SERVICE_ZONE))) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "검진일은 오늘이나 지난 날짜로 입력해 주세요.");
        }
    }

    private void checkFile(MultipartFile file) {
        if (file.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "빈 파일입니다. PDF 파일을 다시 선택해 주세요.");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new BusinessException(ErrorCode.FILE_TOO_LARGE);
        }
        // 형식 이름은 보내는 쪽이 마음대로 적을 수 있어 파일 앞부분도 함께 본다.
        if (!MediaType.APPLICATION_PDF_VALUE.equalsIgnoreCase(file.getContentType())
                || !startsWith(file, PDF_SIGNATURE)) {
            throw new BusinessException(ErrorCode.UNSUPPORTED_MEDIA_TYPE, "PDF 파일만 올릴 수 있습니다.");
        }
    }

    private void checkPhotos(List<MultipartFile> photos) {
        if (!photoSubmissionEnabled) {
            throw new BusinessException(ErrorCode.UNSUPPORTED_MEDIA_TYPE, "PDF 파일만 올릴 수 있습니다.");
        }
        if (photos.size() > MAX_PHOTO_COUNT) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "사진은 10장까지 올릴 수 있어요.");
        }
        long total = 0;
        for (MultipartFile photo : photos) {
            if (photo.isEmpty()) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, "빈 사진이 있어요. 다시 선택해 주세요.");
            }
            if (photo.getSize() > MAX_FILE_SIZE_BYTES) {
                throw new BusinessException(ErrorCode.FILE_TOO_LARGE, "사진은 한 장에 10MB까지 올릴 수 있어요.");
            }
            total += photo.getSize();
        }
        if (total > MAX_PHOTO_TOTAL_BYTES) {
            throw new BusinessException(ErrorCode.FILE_TOO_LARGE, "사진은 모두 합쳐 50MB까지 올릴 수 있어요.");
        }
        photos.forEach(this::checkPhotoType);
    }

    private void checkPhotoType(MultipartFile photo) {
        byte[] signature;
        if (MediaType.IMAGE_JPEG_VALUE.equalsIgnoreCase(photo.getContentType())) {
            signature = JPEG_SIGNATURE;
        } else if (MediaType.IMAGE_PNG_VALUE.equalsIgnoreCase(photo.getContentType())) {
            signature = PNG_SIGNATURE;
        } else {
            signature = null;
        }
        if (signature == null || !startsWith(photo, signature)) {
            throw new BusinessException(ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                    "사진은 JPG·PNG만 올릴 수 있어요. HEIC 사진은 JPG로 바꿔 주세요.");
        }
    }

    private boolean startsWith(MultipartFile file, byte[] signature) {
        try (InputStream content = file.getInputStream()) {
            return Arrays.equals(content.readNBytes(signature.length), signature);
        } catch (IOException e) {
            log.error("올린 파일을 읽지 못했습니다.", e);
            throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE);
        }
    }

    // 첫 제출이거나, 최신 결과지가 반려됐거나, 추출에 실패한 뒤 아직 검수 이력이 없을 때만 낼 수 있다.
    private void checkCanSubmit(Long assignmentId) {
        ExamSubmission latest = submissionRepository
                .findFirstByExamAssignmentIdOrderBySubmittedAtDescIdDesc(assignmentId)
                .orElse(null);
        if (latest == null) {
            return;
        }
        ReviewAction lastAction = reviewRepository.findFirstByExamSubmissionIdOrderByIdDesc(latest.getId())
                .map(ExamSubmissionReview::getAction)
                .orElse(null);
        boolean extractionFailed = latest.getExtractionStatus() == ExtractionStatus.FAILED && lastAction == null;
        switch (ReviewStatus.of(latest.getExtractionStatus(), lastAction)) {
            case REJECTED -> { }
            case EXTRACTING -> throw new BusinessException(ErrorCode.INVALID_STATE,
                    "이미 낸 결과지를 읽고 있습니다. 처리가 끝난 뒤 확인해 주세요.");
            case APPROVED -> throw new BusinessException(ErrorCode.INVALID_STATE,
                    "검수가 끝난 결과지라 다시 제출할 수 없습니다.");
            case PENDING_REVIEW -> {
                if (!extractionFailed) {
                    throw new BusinessException(ErrorCode.INVALID_STATE,
                            "보건 담당자가 결과지를 확인하고 있어 다시 제출할 수 없습니다.");
                }
            }
        }
    }

    private String store(InputStreamSource pdf) {
        try {
            return pdfStorage.store(pdf);
        } catch (PdfStorageException e) {
            // 저장 경로는 응답에 넣지 않고 로그에만 남긴다.
            log.error("결과지 PDF를 저장하지 못했습니다.", e);
            throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE, "파일을 저장하지 못했습니다. 잠시 후 다시 시도해 주세요.");
        }
    }

    private void deleteFileOnRollback(String storageKey) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) {
                    return;
                }
                if (status == STATUS_UNKNOWN) {
                    // 제출이 실제로는 저장됐을 수 있다. 원본을 잃는 것보다 파일을 남기는 편이 안전하다.
                    log.warn("제출 저장 결과를 알 수 없어 PDF를 지우지 않았습니다. storageKey={}", storageKey);
                    return;
                }
                try {
                    pdfStorage.delete(storageKey);
                } catch (PdfStorageException e) {
                    // 원래 실패를 가리지 않게 기록만 하고, 남은 파일은 사람이 지울 수 있게 위치를 적는다.
                    log.error("제출이 취소됐지만 PDF를 지우지 못했습니다. storageKey={}", storageKey, e);
                }
            }
        });
    }

    // 일부 브라우저는 파일 이름에 PC 폴더 경로를 붙여 보내므로 마지막 이름만 쓴다.
    private String toFilename(String original) {
        if (original == null) {
            return FALLBACK_FILENAME;
        }
        String name = original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1)
                .replaceAll("\\p{Cntrl}", "").strip();
        if (name.isEmpty()) {
            return FALLBACK_FILENAME;
        }
        return name.codePointCount(0, name.length()) <= MAX_FILENAME_LENGTH
                ? name : name.substring(0, name.offsetByCodePoints(0, MAX_FILENAME_LENGTH));
    }
}
