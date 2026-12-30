import { afterEach, describe, expect, it } from "vitest";
import client from "./client";
import { getCorpDashboard } from "./corpDashboardApi";

const originalAdapter = client.defaults.adapter;

describe("기업 대시보드 API 함수", () => {
  afterEach(() => {
    client.defaults.adapter = originalAdapter;
  });

  it("UT-FE-CORP-025 검진 연도를 보내고 대시보드 응답 data를 꺼낸다", async () => {
    const data = { examYear: 2025, examTargetCount: 12, completionRate: 50.0 };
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

    await expect(getCorpDashboard(2025)).resolves.toEqual(data);

    expect(calls[0].method).toBe("get");
    expect(calls[0].url).toBe("/dashboards/corp");
    expect(calls[0].params).toEqual({ examYear: 2025 });
  });
});
