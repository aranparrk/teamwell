import { afterEach, describe, expect, it } from "vitest";
import client from "./client";
import {
  getExamAssignment,
  getExamAssignments,
  downloadCorpExamAssignments,
  patchCorpExamAssignmentDueDates,
  reportExamDate,
} from "./examAssignmentApi";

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

describe("getExamAssignment", () => {
  afterEach(() => {
    client.defaults.adapter = originalAdapter;
  });

  it("UT-FE-EMP-011 일정 ID를 주소에 넣고 응답의 data를 꺼내 준다", async () => {
    let sent;
    client.defaults.adapter = async (config) => {
      sent = config;
      return {
        status: 200,
        statusText: "",
        headers: {},
        config,
        data: { data: { assignmentId: 12 } },
      };
    };

    const result = await getExamAssignment(12);

    expect(sent.url).toBe("/employees/me/exam-assignments/12");
    expect(result).toEqual({ assignmentId: 12 });
  });
});

describe("reportExamDate", () => {
  afterEach(() => {
    client.defaults.adapter = originalAdapter;
  });

  it("UT-FE-EMP-049 검진일을 PATCH로 보내고 응답의 data를 꺼내 준다", async () => {
    const reported = {
      assignmentId: 12,
      reportedExamOn: "2026-12-15",
      attendanceStatus: "PENDING_CONFIRMATION",
    };
    let sent;
    client.defaults.adapter = async (config) => {
      sent = config;
      return {
        status: 200,
        statusText: "",
        headers: {},
        config,
        data: { data: reported },
      };
    };

    const result = await reportExamDate(12, "2026-12-15");

    expect(sent.method).toBe("patch");
    expect(sent.url).toBe("/employees/me/exam-assignments/12/reported-date");
    expect(JSON.parse(sent.data)).toEqual({ examinedOn: "2026-12-15" });
    expect(result).toEqual(reported);
  });
});

describe("기업 검진 현황 API 함수", () => {
  afterEach(() => {
    client.defaults.adapter = originalAdapter;
  });

  it("UT-FE-CORP-037 선택한 조건으로 검진 현황 엑셀을 다운로드한다", async () => {
    const file = new Blob(["xlsx"]);
    let sent;
    client.defaults.adapter = async (config) => {
      sent = config;
      return { status: 200, statusText: "", headers: {}, config, data: file };
    };

    const result = await downloadCorpExamAssignments({
      examYear: 2027,
      attendanceStatus: "COMPLETED",
    });

    expect(sent.url).toBe("/exam-assignments/export");
    expect(sent.params).toEqual({
      examYear: 2027,
      attendanceStatus: "COMPLETED",
    });
    expect(sent.responseType).toBe("blob");
    expect(result).toBe(file);
  });

  it("UT-FE-CORP-038 제외 ID와 함께 공통 마감일을 변경한다", async () => {
    let sent;
    const result = { examYear: 2027, dueOn: "2027-12-31", updatedCount: 3 };
    client.defaults.adapter = async (config) => {
      sent = config;
      return {
        status: 200,
        statusText: "",
        headers: {},
        config,
        data: { data: result },
      };
    };

    await expect(
      patchCorpExamAssignmentDueDates({
        examYear: 2027,
        dueOn: "2027-12-31",
        excludeAssignmentIds: [71],
      }),
    ).resolves.toEqual(result);

    expect(sent.method).toBe("patch");
    expect(sent.url).toBe("/exam-assignments/due-date");
    expect(JSON.parse(sent.data)).toEqual({
      examYear: 2027,
      dueOn: "2027-12-31",
      excludeAssignmentIds: [71],
    });
  });
});
