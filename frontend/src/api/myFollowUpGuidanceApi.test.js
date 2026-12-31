import { afterEach, describe, expect, it } from "vitest";
import client from "./client";
import {
  getMyFollowUpGuidance,
  getMyFollowUpGuidances,
  updateChecklistItem,
} from "./myFollowUpGuidanceApi";
import { markNotificationRead } from "./notificationApi";

const originalAdapter = client.defaults.adapter;

describe("myFollowUpGuidanceApi", () => {
  afterEach(() => {
    client.defaults.adapter = originalAdapter;
  });

  it("UT-FE-EMP-027 안내 조회·체크·읽음 처리를 명세의 주소와 값으로 부르고 data를 꺼내 준다", async () => {
    const calls = [];
    client.defaults.adapter = async (config) => {
      calls.push(config);
      return {
        status: 200,
        statusText: "",
        headers: {},
        config,
        data: { data: { ok: calls.length } },
      };
    };

    await getMyFollowUpGuidances({ page: 1 });
    await getMyFollowUpGuidance(55);
    await updateChecklistItem(101, false);
    const last = await markNotificationRead(55);

    expect(calls.map(({ method, url }) => `${method} ${url}`)).toEqual([
      "get /employees/me/follow-up-guidances",
      "get /employees/me/follow-up-guidances/55",
      "patch /employees/me/checklist-items/101",
      "patch /notifications/55",
    ]);
    expect(calls[0].params).toEqual({ page: 1 });
    expect(JSON.parse(calls[2].data)).toEqual({ completed: false });
    expect(JSON.parse(calls[3].data)).toEqual({ read: true });
    expect(last).toEqual({ ok: 4 });
  });
});
