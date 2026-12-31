// 안내 발송 결과 화면(HEALTH-05)에서 쓰는 이름과 규칙. 값은 API-HEALTH-016~018과 같다.

export const READ_STATUS_OPTIONS = [
  { value: "", label: "열람 전체" },
  { value: "READ", label: "열람" },
  { value: "UNREAD", label: "미열람" },
];

export const DELIVERY_STATUS_OPTIONS = [
  { value: "", label: "발송 전체" },
  { value: "SENT", label: "발송 성공" },
  { value: "FAILED", label: "발송 실패" },
];

// 안내를 다시 보낼 수 있는 사후관리 상태. 완료·취소된 건에는 보낼 수 없다(서버도 409로 막는다).
const RETRYABLE_CASE_STATUSES = ["PENDING", "IN_PROGRESS"];

/** 발송에 성공한 적이 없고 사후관리 건이 아직 진행 중이면 다시 보낼 수 있다. */
export function canRetryGuidance({ deliveryStatus, caseStatus }) {
  return (
    deliveryStatus === "FAILED" && RETRYABLE_CASE_STATUSES.includes(caseStatus)
  );
}

/** 다시 보낼 수 없는 이유. 보낼 수 있으면 null. */
export function getRetryBlockedReason({ deliveryStatus, caseStatus }) {
  if (deliveryStatus !== "FAILED") return "이미 직원에게 보낸 안내예요.";
  if (!RETRYABLE_CASE_STATUSES.includes(caseStatus)) {
    return "완료되었거나 지정이 취소된 사후관리 건이라 다시 보낼 수 없어요.";
  }
  return null;
}

/** 직원에게 보낸 안내는 관리 중인 건이고 다시 열 안내문이 있으면 재안내할 수 있다. */
export function canResendGuidance({ deliveryStatus, caseStatus, draftId }) {
  return (
    deliveryStatus === "SENT" && caseStatus === "IN_PROGRESS" && draftId != null
  );
}

/** 확인율(0~1)을 퍼센트 숫자로. 발송에 성공한 건이 없으면 null이라 "-"로 보여 준다. */
export function formatReadRate(readRate) {
  return readRate == null ? "-" : Math.round(readRate * 1000) / 10;
}
