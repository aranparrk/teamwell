import { afterEach, describe, expect, it } from "vitest";
import client from "./client";
import { getMyDashboard } from "./myDashboardApi";

const originalAdapter = client.defaults.adapter;

describe("내 건강 대시보드 API 함수", () => {
  afterEach(() => {
    client.defaults.adapter = originalAdapter;
  });

  it("UT-FE-EMP-036 내 건강 대시보드를 명세의 주소로 부르고 data를 꺼내 준다", async () => {
    const calls = [];
    client.defaults.adapter = async (config) => {
      calls.push(config);
      return {
        status: 200,
        data: { data: { unreadNotificationCount: 4 } },
        headers: {},
        config,
        statusText: "",
      };
    };

    const result = await getMyDashboard();

    expect(result).toEqual({ unreadNotificationCount: 4 });
    expect(calls[0].method).toBe("get");
    expect(calls[0].url).toBe("/dashboards/me");
  });
});
