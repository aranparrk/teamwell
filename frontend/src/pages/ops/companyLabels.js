export const COMPANY_STATUS_OPTIONS = [
  { value: "ALL", label: "전체 상태" },
  { value: "INVITE_REQUIRED", label: "초대 필요" },
  { value: "PENDING", label: "가입 대기" },
  { value: "COMPLETED", label: "가입 완료" },
];

export const INVITE_STATUS_OPTIONS = [
  { value: "ALL", label: "초대 필요 전체" },
  { value: "NOT_SENT", label: "미발송" },
  { value: "FAILED", label: "발송 실패" },
  { value: "EXPIRED", label: "링크 만료" },
];

const INVITATION_BADGES = {
  NOT_SENT: { label: "미발송", tone: "warning" },
  SENT: { label: "가입 대기", tone: "info" },
  FAILED: { label: "발송 실패", tone: "error" },
  EXPIRED: { label: "링크 만료", tone: "warning" },
};

/** 가입을 완료한 기업은 초대 상태가 없으므로(null) 가입 상태를 먼저 본다. */
export function getSignupBadge({ signupStatus, invitationStatus }) {
  return signupStatus === "COMPLETED"
    ? { label: "가입 완료", tone: "success" }
    : INVITATION_BADGES[invitationStatus];
}

/** 초대 필요·가입 대기·가입 완료 세 가지로 묶어 보여 준다(OPS-01 최근 등록 기업). */
export function getSignupSummaryBadge(company) {
  const badge = getSignupBadge(company);
  return company.signupStatus === "COMPLETED" ||
    company.invitationStatus === "SENT"
    ? badge
    : { label: "초대 필요", tone: "warning" };
}

/** 서버가 준 UTC 시각을 브라우저 시간대의 날짜(2026.12.17)로 보여 준다. */
export function formatRegisteredDate(value) {
  const date = new Date(value);
  const pad = (number) => String(number).padStart(2, "0");
  return `${date.getFullYear()}.${pad(date.getMonth() + 1)}.${pad(date.getDate())}`;
}
