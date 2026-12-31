package com.teamwell.backend.examsubmission;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * AI 서비스가 결과지 한 장을 읽은 결과. 이름과 건강정보가 들어 있으므로 통째로 로그에 남기지 않는다(COM-08).
 *
 * @param status         SUCCEEDED 또는 FAILED
 * @param errorCode      실패 이유. 성공이면 null
 * @param name           결과지에 적힌 이름. 못 읽었으면 null
 * @param examinedOn     검진일. 못 읽었으면 null
 * @param judgments      공식 판정. 못 읽었으면 빈 목록
 * @param overallFinding 종합 소견. 못 읽었으면 null
 * @param items          검사 항목. 못 읽었으면 빈 목록
 * @param pageRotations  쪽마다 시계 방향으로 더 돌릴 각도. 사진을 읽지 않았으면 null
 */
public record ExtractionResult(ExtractionStatus status, String errorCode, String name, LocalDate examinedOn,
        List<JudgmentCode> judgments, String overallFinding, List<Item> items, List<Integer> pageRotations) {

    /** 검사 항목 한 줄. 수치와 문자 값 중 하나는 있다. */
    public record Item(String itemCode, String itemName, BigDecimal numericValue, String textValue, String unit,
            String referenceRange) {
    }

    public static ExtractionResult failed(String errorCode) {
        return new ExtractionResult(ExtractionStatus.FAILED, errorCode, null, null, List.of(), null, List.of(),
                null);
    }
}
