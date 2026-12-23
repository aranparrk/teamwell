import { afterEach, describe, expect, it } from "vitest";
import client from "./client";
import { getExamAssignments } from "./examAssignmentApi";

const originalAdapter = client.defaults.adapter;

describe("getExamAssignments", () => {
  afterEach(() => {
    client.defaults.adapter = originalAdapter;
  });

  it("UT-FE-EMP-001 조건을 쿼리로 보내고 응답의 data를 꺼내 준다", async () => {
    const page = {
      items: [],
      page: 0,
      size: 100,
      totalCount: 0,
      totalPages: 0,
    };
    let sent;
    client.defaults.adapter = async (config) => {
      sent = config;
      return {
        status: 200,
        statusText: "",
        headers: {},
        config,
        data: { data: page },
      };
    };

    const result = await getExamAssignments({ size: 100 });

    expect(sent.url).toBe("/employees/me/exam-assignments");
    expect(sent.params).toEqual({ size: 100 });
    expect(result).toEqual(page);
  });
});
