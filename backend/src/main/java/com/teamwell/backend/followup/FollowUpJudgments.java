package com.teamwell.backend.followup;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;

import com.teamwell.backend.examsubmission.JudgmentCode;

/**
 * 사후관리에 쓰는 판정 기준(HEALTH 명세 API-HEALTH-006).
 */
public final class FollowUpJudgments {

    /** 질환 의심. 후보·대상 목록에서 먼저 보여 준다. */
    private static final Set<JudgmentCode> SUSPECTED = EnumSet.of(
            JudgmentCode.GENERAL_DISEASE_SUSPECTED, JudgmentCode.HYPERTENSION_DIABETES_DYSLIPIDEMIA_SUSPECTED);

    /** 사후관리 후보가 되는 판정. 정상A·정상B만 있는 건은 후보가 아니다. */
    private static final Set<JudgmentCode> TARGETS = EnumSet.of(
            JudgmentCode.GENERAL_DISEASE_SUSPECTED, JudgmentCode.HYPERTENSION_DIABETES_DYSLIPIDEMIA_SUSPECTED,
            JudgmentCode.UNDER_TREATMENT);

    private FollowUpJudgments() {
    }

    public static boolean hasSuspected(Collection<JudgmentCode> judgments) {
        return judgments.stream().anyMatch(SUSPECTED::contains);
    }

    public static boolean isUnderTreatment(Collection<JudgmentCode> judgments) {
        return judgments.contains(JudgmentCode.UNDER_TREATMENT);
    }

    public static boolean hasTarget(Collection<JudgmentCode> judgments) {
        return judgments.stream().anyMatch(TARGETS::contains);
    }
}
