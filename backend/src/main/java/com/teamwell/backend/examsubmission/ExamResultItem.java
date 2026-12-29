package com.teamwell.backend.examsubmission;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * 결과지에서 추출한 검사 항목 한 줄(exam_result_items). 수치와 문자 값 중 하나는 반드시 있다(DB CHECK).
 */
@Entity
@Table(name = "exam_result_items")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExamResultItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exam_submission_id", nullable = false)
    private ExamSubmission examSubmission;

    @Column(name = "item_code", nullable = false, length = 64)
    private String itemCode;

    @Column(name = "item_name", nullable = false, length = 100)
    private String itemName;

    @Column(name = "numeric_value", precision = 14, scale = 4)
    private BigDecimal numericValue;

    @Column(name = "text_value", length = 500)
    private String textValue;

    @Column(length = 30)
    private String unit;

    @Column(name = "reference_range", length = 100)
    private String referenceRange;

    /** 결과지에서 읽은 검사 항목 한 줄. */
    public ExamResultItem(ExamSubmission examSubmission, ExtractionResult.Item item) {
        this.examSubmission = examSubmission;
        this.itemCode = item.itemCode();
        this.itemName = item.itemName();
        this.numericValue = item.numericValue();
        this.textValue = item.textValue();
        this.unit = item.unit();
        this.referenceRange = item.referenceRange();
    }
}
