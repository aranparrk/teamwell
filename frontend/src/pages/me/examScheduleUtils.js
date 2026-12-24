/** 수검 상태(attendanceStatus)별 화면 문구와 색 */
export const ATTENDANCE_STATUS_VIEW = {
  NOT_EXAMINED: { label: "미수검", tone: "warning" },
  PENDING_CONFIRMATION: { label: "수검 확인 대기", tone: "info" },
  COMPLETED: { label: "수검 완료", tone: "success" },
  EXCLUDED: { label: "검진 제외", tone: "neutral" },
};

/** 검진 종류(examType)별 화면 문구 */
export const EXAM_TYPE_LABELS = {
  REGULAR: "정기검진",
  ADDITIONAL: "추가검진",
};

// 아직 검진을 마치지 않은 상태. 배너에 올릴 "다음 검진" 후보다.
const OPEN_STATUSES = ["NOT_EXAMINED", "PENDING_CONFIRMATION"];

// "YYYY-MM-DD"를 그날 0시(로컬)로 바꾼다. new Date("YYYY-MM-DD")는 UTC로 읽혀 날짜가 하루 어긋날 수 있다.
function toLocalDate(dateString) {
  const [year, month, day] = dateString.split("-").map(Number);
  return new Date(year, month - 1, day);
}

/**
 * 오늘부터 목표 날짜까지 남은 일수. 오늘이면 0, 지났으면 음수.
 * @param {string} dateString "YYYY-MM-DD"
 * @param {Date} [today] 테스트에서 오늘을 고정할 때 넘긴다.
 */
export function getDaysLeft(dateString, today = new Date()) {
  const base = new Date(today.getFullYear(), today.getMonth(), today.getDate());
  const msPerDay = 24 * 60 * 60 * 1000;
  return Math.round((toLocalDate(dateString) - base) / msPerDay);
}

/**
 * 배너에 보여 줄 "다음 검진"을 고른다. 아직 마치지 않은 일정 중 기한이 가장 빠른 것.
 * @param {{ attendanceStatus: string, dueOn: string | null }[]} items
 * @returns {object | null} 없으면 null
 */
export function pickCurrentAssignment(items) {
  const open = items.filter((item) =>
    OPEN_STATUSES.includes(item.attendanceStatus),
  );
  // 기한이 없는 일정(dueOn null)은 맨 뒤로 보낸다.
  open.sort((a, b) =>
    (a.dueOn ?? "9999-12-31").localeCompare(b.dueOn ?? "9999-12-31"),
  );
  return open[0] ?? null;
}

/** 날짜가 없으면 "미정", 있으면 그대로 보여 준다. */
export function formatDate(dateString) {
  return dateString ?? "미정";
}
