/** 결과지 상태(reviewStatus)별 화면 문구와 색 */
export const REVIEW_STATUS_VIEW = {
  EXTRACTING: { label: "추출 중", tone: "info" },
  PENDING_REVIEW: { label: "검수 대기", tone: "warning" },
  APPROVED: { label: "검수 완료", tone: "success" },
  REJECTED: { label: "반려", tone: "error" },
};

/** 서버의 UTC 시각을 한국 시각 "YYYY-MM-DD HH:mm"으로 바꾼다. */
export function formatDateTime(isoString) {
  // sv-SE 형식이 "YYYY-MM-DD HH:mm"이다.
  return new Date(isoString).toLocaleString("sv-SE", {
    timeZone: "Asia/Seoul",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
  });
}
