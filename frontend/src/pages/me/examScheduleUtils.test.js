import { describe, expect, it } from "vitest";
import {
  getDaysLeft,
  getExamDateError,
  pickCurrentAssignment,
} from "./examScheduleUtils";

describe("getDaysLeft", () => {
  const today = new Date(2026, 11, 22, 15, 30);

  it("UT-FE-EMP-002 오늘부터 목표 날짜까지 남은 일수를 센다", () => {
    expect(getDaysLeft("2026-12-28", today)).toBe(6);
  });

  it("UT-FE-EMP-003 오늘이면 0, 지났으면 음수를 준다", () => {
    expect(getDaysLeft("2026-12-22", today)).toBe(0);
    expect(getDaysLeft("2026-12-20", today)).toBe(-2);
  });
});

describe("pickCurrentAssignment", () => {
  it("UT-FE-EMP-004 마치지 않은 일정 중 기한이 가장 빠른 것을 고른다", () => {
    const items = [
      { assignmentId: 1, attendanceStatus: "COMPLETED", dueOn: "2025-12-31" },
      {
        assignmentId: 2,
        attendanceStatus: "NOT_EXAMINED",
        dueOn: "2026-12-31",
      },
      {
        assignmentId: 3,
        attendanceStatus: "PENDING_CONFIRMATION",
        dueOn: "2026-06-30",
      },
    ];

    expect(pickCurrentAssignment(items).assignmentId).toBe(3);
  });

  it("UT-FE-EMP-005 마치지 않은 일정이 없으면 null을 준다", () => {
    const items = [
      { assignmentId: 1, attendanceStatus: "COMPLETED", dueOn: "2025-12-31" },
      { assignmentId: 2, attendanceStatus: "EXCLUDED", dueOn: null },
    ];

    expect(pickCurrentAssignment(items)).toBeNull();
    expect(pickCurrentAssignment([])).toBeNull();
  });
});

describe("getExamDateError", () => {
  it("UT-FE-EMP-050 오늘과 지난 날짜는 통과하고 빈 값과 내일은 막는다", () => {
    // 한국 오전 8시는 UTC로 전날이라, 날짜를 UTC로 세면 오늘이 막힌다.
    const today = new Date(2026, 11, 22, 8, 0);

    expect(getExamDateError("2026-12-22", today)).toBeNull();
    expect(getExamDateError("2025-09-12", today)).toBeNull();
    expect(getExamDateError("2026-12-23", today)).toBe(
      "검진일은 오늘이나 지난 날짜로 입력해 주세요.",
    );
    expect(getExamDateError("", today)).toBe("검진일을 입력해 주세요.");
  });
});
