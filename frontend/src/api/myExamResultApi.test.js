import { afterEach, describe, expect, it } from "vitest";
import client from "./client";
import { getMyExamResult, getMyExamResults } from "./myExamResultApi";

const originalAdapter = client.defaults.adapter;

describe("myExamResultApi", () => {
  afterEach(() => {
    client.defaults.adapter = originalAdapter;
  });

  it("UT-FE-EMP-041 검진 결과 목록·상세를 명세의 주소로 부르고 data를 꺼내 준다", async () => {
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

    await getMyExamResults({ page: 1 });
    const last = await getMyExamResult(31);

    expect(calls.map(({ method, url }) => `${method} ${url}`)).toEqual([
      "get /employees/me/exam-results",
      "get /employees/me/exam-results/31",
    ]);
    expect(calls[0].params).toEqual({ page: 1 });
    expect(last).toEqual({ ok: 2 });
  });
});
