import { afterEach, describe, expect, it } from "vitest";
import client from "./client";
import {
  getCorpExamReminderHistory,
  sendCorpExamReminders,
} from "./corpExamReminderApi";

const originalAdapter = client.defaults.adapter;

describe("기업 검진 독려 API 함수", () => {
  afterEach(() => {
    client.defaults.adapter = originalAdapter;
  });

  it("UT-FE-CORP-027 선택한 대상을 보내고 발송 이력을 조회한다", async () => {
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

    await expect(sendCorpExamReminders([101, 102])).resolves.toEqual(result);
    await expect(
      getCorpExamReminderHistory({ page: 0, size: 10 }),
    ).resolves.toEqual(history);

    expect(calls[0].url).toBe("/exam-reminders");
    expect(JSON.parse(calls[0].data)).toEqual({ assignmentIds: [101, 102] });
    expect(calls[1].url).toBe("/exam-reminders");
    expect(calls[1].params).toEqual({ page: 0, size: 10 });
  });
});
