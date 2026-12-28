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

// 확인 대기인 결과지에서 추출 코드(extractionErrorCode)마다 보여 주는 안내
export const EXTRACTION_ERROR_MESSAGES = {
  NAME_MISMATCH:
    "결과지의 이름이 직원 이름과 달라요. 본인 결과지가 맞는지 확인해 주세요.",
  NAME_NOT_FOUND:
    "결과지에서 이름을 읽지 못했어요. 본인 결과지가 맞는지 확인해 주세요.",
  ENCRYPTED_PDF:
    "비밀번호가 걸린 결과지라 읽지 못했어요. 열리지 않으면 반려해 주세요.",
  OCR_DISABLED:
    "사진으로 된 결과지라 자동으로 읽지 못했어요. 원본을 보고 직접 입력해 주세요.",
};

// 위에 없는 실패 코드의 안내
export const EXTRACTION_FAILED_MESSAGE =
  "결과지 글자를 읽지 못했어요. 원본을 확인해 주세요.";

// 반려할 때 고르는 흔한 사유(HEALTH 명세 API-HEALTH-004 반려 기준). 고르면 사유 칸에 문장이 채워지고 고쳐 쓸 수 있다.
export const REJECTION_REASONS = [
  {
    value: "NOT_OWNER",
    label: "본인 결과지가 아님",
    text: "본인의 결과지가 아닙니다(이름·생년월일 불일치). 본인의 결과지를 다시 제출해 주세요.",
  },
  {
    value: "WRONG_YEAR",
    label: "해당 연도 검진이 아님",
    text: "해당 연도의 검진 결과지가 아닙니다. 해당 연도 결과지를 다시 제출해 주세요.",
  },
  {
    value: "NOT_GENERAL_EXAM",
    label: "일반건강진단 결과지가 아님",
    text: "일반건강진단 결과지가 아닙니다. 일반건강진단 결과지를 다시 제출해 주세요.",
  },
  {
    value: "UNREADABLE",
    label: "글자를 읽을 수 없음",
    text: "글자를 읽을 수 없습니다(흐림·잘림). 선명한 결과지를 다시 제출해 주세요.",
  },
  {
    value: "MISSING_PAGES",
    label: "쪽 누락",
    text: "결과지의 일부 쪽이 빠져 있습니다. 모든 쪽이 담긴 결과지를 다시 제출해 주세요.",
  },
  {
    value: "NO_JUDGMENT",
    label: "판정이 없음",
    text: "결과지에서 판정을 확인할 수 없습니다. 판정이 담긴 결과지를 다시 제출해 주세요.",
  },
];

// 반려·승인 취소 사유 최대 글자 수(서버 제한과 같다)
export const REASON_MAX_LENGTH = 500;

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
