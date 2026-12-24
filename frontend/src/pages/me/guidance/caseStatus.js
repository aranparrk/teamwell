/** 사후관리 상태(caseStatus)별 화면 문구와 색. 이름은 보건 담당자 화면과 같다. */
export const CASE_STATUS_VIEW = {
  PENDING: { label: "안내 전", tone: "warning" },
  IN_PROGRESS: { label: "관리 중", tone: "info" },
  COMPLETED: { label: "관리 완료", tone: "success" },
  CANCELED: { label: "지정 취소", tone: "neutral" },
};

/** 끝난 사후관리인지. 끝났으면 실천 항목을 바꿀 수 없다(서버도 409로 막는다). */
export function isClosedCase(caseStatus) {
  return caseStatus === "COMPLETED" || caseStatus === "CANCELED";
}
