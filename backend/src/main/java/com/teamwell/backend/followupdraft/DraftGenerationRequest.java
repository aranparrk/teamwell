package com.teamwell.backend.followupdraft;

import java.math.BigDecimal;
import java.util.List;

import com.teamwell.backend.examsubmission.JudgmentCode;

/**
 * AI에게 보내는 내용. 판정과 검사 수치만 담는다. 이름·사번·생년월일은 이 타입에 칸이 없어서 담을 수 없다.
 * 결과지의 종합 소견은 글 속에 이름이 섞일 수 있어 보내지 않는다(API-HEALTH-011).
 *
 * @param judgments 결과지의 공식 판정
 * @param items 검사 수치
 */
public record DraftGenerationRequest(List<JudgmentCode> judgments, List<Item> items) {

    /** 검사 항목 한 줄. 수치와 문자 값 중 하나는 있다. */
    public record Item(String code, String name, BigDecimal numericValue, String textValue, String unit,
            String referenceRange) {
    }
}
