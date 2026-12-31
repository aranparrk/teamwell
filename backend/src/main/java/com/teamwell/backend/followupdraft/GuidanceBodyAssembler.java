package com.teamwell.backend.followupdraft;

import com.teamwell.backend.followup.FollowUpJudgments;
import com.teamwell.backend.followup.JudgmentLabels;
import com.teamwell.backend.examsubmission.JudgmentCode;
import java.util.Collection;

/**
 * 직원에게 보낼 안내문을 판정별로 정해 둔 문장으로 만든다. 진단이나 처방 표현은 쓰지 않고
 * 확진검사를 권유하는 데까지만 한다(서비스 정책 4장). 이름은 보낼 때 채운다.
 */
public final class GuidanceBodyAssembler {

    private static final String TEMPLATE = """
            {employeeName}님, 건강검진 결과를 안내드려요.

            [검진 결과]
            이번 건강검진의 공식 판정은 "%s"%s.

            [다음에 할 일]
            %s

            [문의]
            궁금한 점은 회사 보건 담당자에게 문의해 주세요.""";

    private GuidanceBodyAssembler() {
    }

    public static String assemble(Collection<JudgmentCode> judgments) {
        String labels = JudgmentLabels.join(judgments);
        // 받침이 있는 이름은 "질환의심"뿐이다. 유질환자·정상B(경계)·정상A로 끝나면 "예요"가 맞다.
        String ending = labels.endsWith("의심") ? "이에요" : "예요";
        return TEMPLATE.formatted(labels, ending, nextStep(judgments));
    }

    private static String nextStep(Collection<JudgmentCode> judgments) {
        boolean suspected = FollowUpJudgments.hasSuspected(judgments);
        boolean underTreatment = FollowUpJudgments.isUnderTreatment(judgments);
        if (suspected && underTreatment) {
            return "다니시는 병원 진료를 꾸준히 이어 가 주세요. 다음 진료 때 이번 결과지를 함께 보여 주세요.";
        }
        if (suspected) {
            return "정확한 확인을 위해 가까운 병원에서 확진검사를 받아 주세요.";
        }
        if (underTreatment) {
            return "다니시는 병원 진료를 꾸준히 이어 가 주세요.";
        }
        return "이번 결과를 확인하고, 궁금한 점은 보건 담당자와 상담해 주세요.";
    }
}
