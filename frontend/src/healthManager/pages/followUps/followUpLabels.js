// 사후관리 화면에서 쓰는 서버 코드 → 화면 글자. 값은 API-HEALTH 명세 008·009와 같다.

export const DELIVERY_STATUSES = {
  SENT: "발송 성공",
  FAILED: "발송 실패",
};

// 지정 사유 최대 글자 수(서버 제한과 같다)
export const DESIGNATION_REASON_MAX_LENGTH = 500;

// 관리 완료·지정 취소 메모 최대 글자 수(서버 제한과 같다)
export const CLOSURE_NOTE_MAX_LENGTH = 500;

/**
 * 추가검진 결과지가 아직 승인되지 않았는지. 가장 최근 추가검진 기준이고, 추가검진을 요청하지 않았으면 false예요.
 * 결과지를 아직 안 냈으면(reviewStatus가 null) 승인 전으로 봐요. 서버는 막지 않고 화면이 한 번 물어봐요.
 */
export function hasUnapprovedAdditionalExam(additionalExams = []) {
  if (additionalExams.length === 0) return false;
  return additionalExams.at(-1).reviewStatus !== "APPROVED";
}

// 안내문을 어떻게 만들었는지. 값은 서버의 source와 같다.
export const DRAFT_SOURCES = { AI: "AI 초안", MANUAL: "직접 작성" };
