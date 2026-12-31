package com.teamwell.backend.examsubmission;

import java.time.LocalDate;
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
 * 결과지 PDF 제출 한 건(exam_submissions). 재제출은 같은 검진 대상에 새 행으로 쌓인다.
 * 임직원이 제출하면 추출 대기(PENDING)로 시작하고, 보건 담당자는 승인할 때 검진일을 채우거나 고칠 수 있다.
 */
@Entity
@Table(name = "exam_submissions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExamSubmission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exam_assignment_id", nullable = false)
    private ExamAssignment examAssignment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submitted_by_account_id", nullable = false)
    private Account submittedByAccount;

    // 저장소 안의 파일 위치. 저장 방식은 PdfStorage가 해석한다.
    @Column(name = "pdf_storage_key", nullable = false, length = 512)
    private String pdfStorageKey;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "file_size_bytes", nullable = false)
    private Integer fileSizeBytes;

    // 못 읽은 경우 null
    @Column(name = "examined_on")
    private LocalDate examinedOn;

    @Enumerated(EnumType.STRING)
    @Column(name = "extraction_status", nullable = false)
    private ExtractionStatus extractionStatus;

    @Column(name = "extraction_error_code", length = 50)
    private String extractionErrorCode;

    // 추출이 끝난 시각(UTC). 끝나기 전에는 null이고, 추출 작업이 채운다.
    @Column(name = "extracted_at")
    private LocalDateTime extractedAt;

    // 검진기관의 종합 소견 원문
    @Column(name = "overall_finding", columnDefinition = "text")
    private String overallFinding;

    // 이 제출에서 동의한 동의문 버전과 동의 시각(UTC). 제출마다 새로 받는다.
    @Column(name = "consent_policy_version", length = 30)
    private String consentPolicyVersion;

    @Column(name = "consented_at")
    private LocalDateTime consentedAt;

    // DB 기본값(CURRENT_TIMESTAMP)으로 채운다. 서버 시각(UTC) 기준이다.
    @Column(name = "submitted_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime submittedAt;

    /** 임직원이 새로 낸 결과지. 아직 읽지 않았으므로 추출 대기(PENDING)로 시작한다. */
    public ExamSubmission(ExamAssignment examAssignment, Account submittedByAccount, StoredPdf pdf,
            LocalDate examinedOn, String consentPolicyVersion, LocalDateTime consentedAt) {
        this.examAssignment = examAssignment;
        this.submittedByAccount = submittedByAccount;
        this.pdfStorageKey = pdf.storageKey();
        this.originalFilename = pdf.originalFilename();
        this.fileSizeBytes = pdf.sizeBytes();
        this.examinedOn = examinedOn;
        this.extractionStatus = ExtractionStatus.PENDING;
        this.consentPolicyVersion = consentPolicyVersion;
        this.consentedAt = consentedAt;
    }

    /** 저장소에 이미 저장한 PDF 한 개. */
    public record StoredPdf(String storageKey, String originalFilename, int sizeBytes) {
    }

    /**
     * 읽기에 성공했다. 검진일은 직원이 적은 날짜가 있으면 그대로 둔다.
     *
     * @param nameCheckCode 보건 담당자가 이름을 확인해야 하면 그 코드, 아니면 null
     */
    public void succeedExtraction(LocalDate examinedOn, String overallFinding, String nameCheckCode,
            LocalDateTime extractedAt) {
        fillExaminedOn(examinedOn);
        this.overallFinding = overallFinding;
        this.extractionStatus = ExtractionStatus.SUCCEEDED;
        this.extractionErrorCode = nameCheckCode;
        this.extractedAt = extractedAt;
    }

    /** 읽기에 실패했다. 실패해도 추출은 끝난 것이므로 확인 대기로 넘어간다. */
    public void failExtraction(String errorCode, LocalDateTime extractedAt) {
        this.extractionStatus = ExtractionStatus.FAILED;
        this.extractionErrorCode = errorCode;
        this.extractedAt = extractedAt;
    }

    /** 저장한 PDF를 바로 세운 파일로 바꾼다. 직원이 낸 파일 이름은 그대로 둔다. */
    public void replacePdf(String storageKey, int sizeBytes) {
        this.pdfStorageKey = storageKey;
        this.fileSizeBytes = sizeBytes;
    }

    /** 보건 담당자가 원본을 보고 검진일을 채우거나 고친다. */
    public void changeExaminedOn(LocalDate value) {
        this.examinedOn = value;
    }

    /**
     * 비어 있는 검진일만 채운다. 이미 있는 값은 바꾸지 않는다.
     *
     * @return 실제로 채웠으면 true
     */
    public boolean fillExaminedOn(LocalDate value) {
        if (examinedOn != null) {
            return false;
        }
        examinedOn = value;
        return true;
    }
}
