// 보건 담당자 화면 5개가 함께 쓰는 이름과 업무 규칙이에요.
// 코드 값은 backend의 V1__create_initial_schema.sql ENUM과 같아요.

export const JUDGMENTS = {
  GENERAL_DISEASE_SUSPECTED: { label: "일반 질환의심", tone: "danger" },
  HYPERTENSION_DIABETES_DYSLIPIDEMIA_SUSPECTED: {
    label: "고혈압·당뇨병 질환의심",
    tone: "danger",
  },
  UNDER_TREATMENT: { label: "유질환자", tone: "neutral" },
  NORMAL_B: { label: "정상B(경계)", tone: "warning" },
  NORMAL_A: { label: "정상A", tone: "success" },
};

export const SUSPECTED_JUDGMENTS = [
  "GENERAL_DISEASE_SUSPECTED",
  "HYPERTENSION_DIABETES_DYSLIPIDEMIA_SUSPECTED",
];

// 사후관리 대상으로 지정할 수 있는 판정이에요.
// 정상B도 대상에 넣기로 정해지면 아래 목록에 "NORMAL_B"만 추가하면 돼요.
export const FOLLOW_UP_TARGET_JUDGMENTS = [
  ...SUSPECTED_JUDGMENTS,
  "UNDER_TREATMENT",
];

export const FOLLOW_UP_STATUSES = {
  PENDING: { label: "안내 전", color: "var(--color-warning-text)" },
  IN_PROGRESS: { label: "관리 중", color: "var(--color-info-text)" },
  COMPLETED: { label: "관리 완료", color: "var(--color-success-text)" },
  CANCELED: { label: "지정 취소", color: "var(--color-text-muted)" },
};

// 건수를 세는 진행 상태. 지정 취소는 건수에 넣지 않아요(API-HEALTH-005, 008).
export const COUNTED_FOLLOW_UP_STATUSES = [
  "PENDING",
  "IN_PROGRESS",
  "COMPLETED",
];

export const EXTRACTION_STATUSES = {
  PENDING: { label: "대기", tone: "neutral" },
  PROCESSING: { label: "처리 중", tone: "neutral" },
  SUCCEEDED: { label: "성공", tone: "success" },
  FAILED: { label: "실패", tone: "danger" },
};

// WAITING은 DB 값이 아니라 "아직 승인·반려 기록이 없음"을 뜻해요.
export const REVIEW_STATUSES = {
  WAITING: { label: "확인 대기", tone: "warning" },
  APPROVED: { label: "승인", tone: "success" },
  REJECTED: { label: "반려", tone: "danger" },
};

export const EXAM_TYPES = { REGULAR: "정기 검진", ADDITIONAL: "병원 검사" };

export const HOSPITAL_RESULT_STATUSES = {
  SUBMITTED: { label: "제출함", tone: "success" },
  WAITING: { label: "기다림", tone: "neutral" },
  OVERDUE: { label: "기한 지남", tone: "warning" },
};

// 병원 검사 결과지 제출 기한은 팀에서 아직 정하지 않아 임시로 30일을 써요.
export const HOSPITAL_RESULT_DUE_DAYS = 30;

const NAME_PLACEHOLDER = "○○○";

export function hasSuspectedJudgment(judgmentCodes) {
  return judgmentCodes.some((code) => SUSPECTED_JUDGMENTS.includes(code));
}

export function canBeFollowUpTarget(judgmentCodes) {
  return judgmentCodes.some((code) =>
    FOLLOW_UP_TARGET_JUDGMENTS.includes(code),
  );
}

export function formatJudgments(judgmentCodes) {
  return judgmentCodes.map((code) => JUDGMENTS[code].label).join(", ");
}

export function formatDate(value) {
  return value ? value.slice(0, 10).replaceAll("-", ".") : "-";
}

/** 참고치 글자("70~99", "120 미만" 등)와 수치를 비교해 HIGH, LOW, IN_RANGE, UNKNOWN을 돌려줘요. */
export function compareWithReference({ numericValue, referenceRange }) {
  if (numericValue == null || !referenceRange) return "UNKNOWN";

  const range = referenceRange.match(/^([\d.]+)\s*~\s*([\d.]+)$/);
  if (range) {
    if (numericValue < Number(range[1])) return "LOW";
    return numericValue > Number(range[2]) ? "HIGH" : "IN_RANGE";
  }

  const limit = referenceRange.match(/^([\d.]+)\s*(미만|이하|이상)$/);
  if (!limit) return "UNKNOWN";

  const limitValue = Number(limit[1]);
  if (limit[2] === "미만")
    return numericValue < limitValue ? "IN_RANGE" : "HIGH";
  if (limit[2] === "이하")
    return numericValue <= limitValue ? "IN_RANGE" : "HIGH";
  return numericValue >= limitValue ? "IN_RANGE" : "LOW";
}

/** 판정 안내는 AI가 쓰지 않고 판정별로 정해 둔 문구를 써요. 이름은 보낼 때 넣어요. */
export function getFixedGuidance(judgmentCodes) {
  const suspected = judgmentCodes.filter((code) =>
    SUSPECTED_JUDGMENTS.includes(code),
  );
  const greeting = `${NAME_PLACEHOLDER} 님, 이번 건강검진에서`;

  if (suspected.length > 0) {
    let reason = "정확한 진단을 위해 병원 진료와 확진검사가";
    if (suspected.length > 1) {
      reason = "정확한 확인을 위해 병원 진료와 검사가";
    } else if (suspected[0] !== "GENERAL_DISEASE_SUSPECTED") {
      reason = "혈압·혈당 확인을 위해 진료와 검사가";
    }
    return `${greeting} ${reason} 필요하다는 결과(${formatJudgments(suspected)})가 나왔어요. 가까운 병원에서 진료와 검사를 받고 결과지를 올려 주세요.`;
  }

  if (judgmentCodes.includes("UNDER_TREATMENT")) {
    return `${greeting} 현재 치료 중인 질환이 확인됐어요(유질환자). 다니시는 병원의 진료를 계속 이어 가 주세요.`;
  }

  return `${greeting} 지금은 이상이 없지만 생활습관 관리가 필요하다는 결과(정상B·경계)가 나왔어요.`;
}

export function fillEmployeeName(text, name) {
  return text.replaceAll(NAME_PLACEHOLDER, name);
}
