import { expect, it } from "vitest";
import { getNotificationPath } from "./getNotificationPath";

it("UT-FE-COMMON-027 알림 종류마다 맞는 화면 주소를 준다", () => {
  const base = { notificationId: 5, examAssignmentId: 7 };

  expect(getNotificationPath({ ...base, type: "EXAM_REJECTED" })).toBe(
    "/me/exams/7/submissions",
  );
  expect(getNotificationPath({ ...base, type: "FOLLOW_UP_GUIDANCE" })).toBe(
    "/me/guidance/5",
  );
  expect(getNotificationPath({ ...base, type: "CONSULTATION_SCHEDULE" })).toBe(
    "/me/guidance",
  );
  expect(getNotificationPath({ ...base, type: "EXAM_REMINDER" })).toBe("/me");
  expect(getNotificationPath({ ...base, type: "EXAM_SCHEDULE" })).toBe("/me");
});
