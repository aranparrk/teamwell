package com.teamwell.backend.followup;

import com.teamwell.backend.examsubmission.JudgmentCode;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 판정의 한글 이름. 직원이 읽는 글에 쓰며 화면(healthManager/rules.js)과 같은 글자를 쓴다.
 */
public final class JudgmentLabels {

    // 넣은 순서가 글에 적는 순서다: 질환의심, 유질환자, 정상B, 정상A
    private static final Map<JudgmentCode, String> LABELS = new LinkedHashMap<>();

    static {
        LABELS.put(JudgmentCode.GENERAL_DISEASE_SUSPECTED, "일반 질환의심");
        LABELS.put(JudgmentCode.HYPERTENSION_DIABETES_DYSLIPIDEMIA_SUSPECTED, "고혈압·당뇨병 질환의심");
        LABELS.put(JudgmentCode.UNDER_TREATMENT, "유질환자");
        LABELS.put(JudgmentCode.NORMAL_B, "정상B(경계)");
        LABELS.put(JudgmentCode.NORMAL_A, "정상A");
    }

    private JudgmentLabels() {
    }

    /** 판정 이름을 정해진 순서로 쉼표로 잇는다. */
    public static String join(Collection<JudgmentCode> judgments) {
        return LABELS.entrySet().stream()
                .filter(entry -> judgments.contains(entry.getKey()))
                .map(Map.Entry::getValue)
                .collect(Collectors.joining(", "));
    }
}
