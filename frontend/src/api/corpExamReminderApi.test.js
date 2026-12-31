import { afterEach, describe, expect, it } from "vitest";
import client from "./client";
import {
  getCorpExamReminderHistory,
  retryCorpExamReminder,
  sendCorpExamReminders,
} from "./corpExamReminderApi";

const originalAdapter = client.defaults.adapter;

describe("기업 검진 독려 API 함수", () => {
  afterEach(() => {
    client.defaults.adapter = originalAdapter;
  });

  it("UT-FE-CORP-027 알림 요청을 보내고 조건으로 이력을 조회한다", async () => {
    const calls = [];
    const result = { requestedCount: 2, sentCount: 1, failedCount: 1 };
    const history = {
      items: [],
      page: 0,
      size: 10,
      totalCount: 0,
      totalPages: 0,
    };
    client.defaults.adapter = async (config) => {
      calls.push(config);
      return {
        status: 200,
        data: { data: config.method === "post" ? result : history },
        headers: {},
        config,
        statusText: "",
      };
    };

    const request = {
      notificationType: "EXAM_REMINDER",
      assignmentIds: [101, 102],
      message: "안내 문구(가짜)",
    };
    await expect(sendCorpExamReminders(request)).resolves.toEqual(result);
    await expect(
      getCorpExamReminderHistory({
        employeeId: 101,
        notificationType: "EXAM_REMINDER",
        deliveryStatus: "FAILED",
        startDate: "2026-12-01",
        endDate: "2026-12-30",
        page: 0,
        size: 10,
      }),
    ).resolves.toEqual(history);

    expect(calls[0].url).toBe("/exam-notifications");
    expect(JSON.parse(calls[0].data)).toEqual(request);
    expect(calls[1].url).toBe("/exam-notifications/history");
    expect(calls[1].params).toEqual({
      employeeId: 101,
      notificationType: "EXAM_REMINDER",
      deliveryStatus: "FAILED",
      startDate: "2026-12-01",
      endDate: "2026-12-30",
      page: 0,
      size: 10,
    });
  });

  it("UT-FE-CORP-036 실패한 알림 재발송 주소로 요청한다", async () => {
    const calls = [];
    const result = {
      notificationId: 201,
      deliveryStatus: "SENT",
      attemptedAt: "2026-12-31T00:00:00Z",
      failureReason: null,
    };
    client.defaults.adapter = async (config) => {
      calls.push(config);
      return {
        status: 200,
        data: { data: result },
        headers: {},
        config,
        statusText: "",
      };
    };

    await expect(retryCorpExamReminder(201)).resolves.toEqual(result);

    expect(calls[0].method).toBe("post");
    expect(calls[0].url).toBe("/exam-notifications/201/resend");
  });
});
