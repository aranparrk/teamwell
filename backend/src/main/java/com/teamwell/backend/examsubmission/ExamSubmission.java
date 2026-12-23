package com.teamwell.backend.examsubmission;

import java.time.LocalDate;
import java.time.LocalDateTime;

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
 * 제출(저장)은 임직원 제출 담당 범위다. 여기서는 읽기와, 보건 담당자가 못 읽은 검진일을 채우는 일만 한다.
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

    // 저장소 안의 파일 위치. 저장 방식은 PdfStorage가 해석한다.
    @Column(name = "pdf_storage_key", nullable = false, length = 512)
    private String pdfStorageKey;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    // 못 읽은 경우 null
    @Column(name = "examined_on")
    private LocalDate examinedOn;

    @Enumerated(EnumType.STRING)
    @Column(name = "extraction_status", nullable = false)
    private ExtractionStatus extractionStatus;

    @Column(name = "extraction_error_code", length = 50)
    private String extractionErrorCode;

    // 검진기관의 종합 소견 원문
    @Column(name = "overall_finding", columnDefinition = "text")
    private String overallFinding;

    // DB 기본값(CURRENT_TIMESTAMP)으로 채운다. 서버 시각(UTC) 기준이다.
    @Column(name = "submitted_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime submittedAt;

    /**
     * 기계가 못 읽은 검진일을 보건 담당자가 직접 채운다. 이미 읽은 값은 바꾸지 않는다.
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
