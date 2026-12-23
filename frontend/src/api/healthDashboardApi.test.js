import { beforeEach, describe, expect, it } from "vitest";
import client from "./client";
import { getHealthDashboard } from "./healthDashboardApi";

// 실제 서버 대신 요청을 기록하고 정해 둔 응답을 돌려주는 가짜 adapter
function mockServer(data) {
  const calls = [];
  client.defaults.adapter = async (config) => {
    calls.push(config);
    return { status: 200, data: { data }, headers: {}, config, statusText: "" };
  };
  return calls;
}

describe("보건관리 대시보드 API 함수", () => {
  beforeEach(() => {
    client.defaults.adapter = undefined;
  });

  it("UT-FE-HEALTH-033 검진 연도를 쿼리로 보내고 data를 꺼내 준다", async () => {
    const calls = mockServer({ assignmentCount: 120 });

    const result = await getHealthDashboard(2026);

    expect(result).toEqual({ assignmentCount: 120 });
    expect(calls[0].url).toBe("/dashboards/health");
    expect(calls[0].params).toEqual({ examYear: 2026 });
  });

  it("UT-FE-HEALTH-034 연도를 안 주면 쿼리 없이 불러 서버가 올해로 보게 한다", async () => {
    const calls = mockServer({ assignmentCount: 0 });

    await getHealthDashboard();

    expect(calls[0].params).toEqual({});
  });
});
