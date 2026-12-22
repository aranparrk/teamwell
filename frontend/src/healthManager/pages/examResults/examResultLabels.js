// 검진 결과 화면에서 쓰는 서버 코드 → 화면 글자. 값은 API-HEALTH 명세 2.1의 결과지 상태와 같다.

export const REVIEW_STATUSES = {
  EXTRACTING: { label: "글자 읽는 중", tone: "neutral" },
  PENDING_REVIEW: { label: "확인 대기", tone: "warning" },
  APPROVED: { label: "승인", tone: "success" },
  REJECTED: { label: "반려", tone: "danger" },
};

export const REVIEW_ACTIONS = {
  APPROVED: "승인",
  REJECTED: "반려",
  APPROVAL_REVOKED: "승인 취소",
};

export const SORT_OPTIONS = [
  { value: "submittedAt,desc", label: "최근 제출순" },
  { value: "submittedAt,asc", label: "오래된 제출순" },
  { value: "employeeName,asc", label: "이름 가나다순" },
  { value: "employeeName,desc", label: "이름 역순" },
];

export const PAGE_SIZE = 10;

/** 검진 연도 선택지: 올해부터 4년 전까지 */
export function getYearOptions(thisYear = new Date().getFullYear()) {
  return Array.from({ length: 5 }, (_, index) => thisYear - index);
}

/** 서버가 준 UTC 시각(예: 2026-12-17T05:00:00Z)을 브라우저 시간대의 날짜로 보여 준다. */
export function formatSubmittedAt(value) {
  if (!value) return "-";
  const date = new Date(value);
  const pad = (number) => String(number).padStart(2, "0");
  return `${date.getFullYear()}.${pad(date.getMonth() + 1)}.${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`;
}
