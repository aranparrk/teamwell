import { afterEach, describe, expect, it } from "vitest";
import client from "./client";
import { getCorpDashboard } from "./corpDashboardApi";

const originalAdapter = client.defaults.adapter;

describe("기업 대시보드 API 함수", () => {
  afterEach(() => {
    client.defaults.adapter = originalAdapter;
  });

  it("올해 기업 대시보드를 불러오고 data를 꺼낸다", async () => {
    const data = { assignmentCount: 12, completionRate: 0.5 };
    const calls = [];
    client.defaults.adapter = async (config) => {
      calls.push(config);
      return {
        status: 200,
        data: { data },
        headers: {},
        config,
        statusText: "",
      };
    };

    await expect(getCorpDashboard()).resolves.toEqual(data);

    expect(calls[0].method).toBe("get");
    expect(calls[0].url).toBe("/dashboards/corp");
  });
});
