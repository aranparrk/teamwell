package com.teamwell.backend.followupguidance;

/**
 * 안내문 본문의 이름 자리표시를 직원 이름으로 바꾼다.
 * 자리표시 방식은 AI 담당과 아직 협의 중이라 임시 값이다(HEALTH 명세 4장 미확정). 확정되면 상수만 바꾼다.
 */
public final class GuidanceBodyRenderer {

    /** 임시 자리표시. 본문에 이 글자가 있으면 직원 이름으로 바꾼다. */
    static final String NAME_PLACEHOLDER = "{employeeName}";

    private GuidanceBodyRenderer() {
    }

    /**
     * 글자 그대로 바꾼다(정규식을 쓰지 않으므로 이름이나 본문에 $, 중괄호가 있어도 안전하다).
     * 자리표시가 없으면 본문을 그대로 돌려준다.
     */
    public static String render(String body, String employeeName) {
        return body.replace(NAME_PLACEHOLDER, employeeName);
    }
}
