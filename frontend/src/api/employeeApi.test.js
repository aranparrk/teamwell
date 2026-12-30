import { afterEach, describe, expect, it } from "vitest";
import client from "./client";
import {
  createEmployee,
  downloadEmployeeExcelTemplate,
  getEmployee,
  getEmployees,
  patchEmployee,
  registerEmployeesFromExcel,
  resignEmployee,
  validateEmployeeExcel,
} from "./employeeApi";

const originalAdapter = client.defaults.adapter;

describe("임직원 API 함수", () => {
  afterEach(() => {
    client.defaults.adapter = originalAdapter;
  });

  it("UT-FE-CORP-001 목록 검색은 빈 조건을 빼고 API-CORP-002를 호출한다", async () => {
    const calls = [];
    client.defaults.adapter = async (config) => {
      calls.push(config);
      return {
        status: 200,
        data: {
          data: { items: [], page: 0, size: 10, totalCount: 0, totalPages: 0 },
        },
        headers: {},
        config,
        statusText: "",
      };
    };

    expect(
      await getEmployees({
        keyword: "홍길동",
        employmentStatus: "ACTIVE",
        page: 0,
        size: 10,
        empty: "",
      }),
    ).toEqual({ items: [], page: 0, size: 10, totalCount: 0, totalPages: 0 });
    expect(calls[0].url).toBe("/employees");
    expect(calls[0].params).toEqual({
      keyword: "홍길동",
      employmentStatus: "ACTIVE",
      page: 0,
      size: 10,
    });
  });

  it("UT-FE-CORP-002 상세 조회는 employeeId를 경로에 넣는다", async () => {
    const calls = [];
    client.defaults.adapter = async (config) => {
      calls.push(config);
      return {
        status: 200,
        data: { data: { employeeId: 12 } },
        headers: {},
        config,
        statusText: "",
      };
    };

    expect(await getEmployee(12)).toEqual({ employeeId: 12 });
    expect(calls[0].url).toBe("/employees/12");
  });

  it("UT-FE-CORP-003 등록과 부분 수정은 각각 POST와 PATCH를 호출한다", async () => {
    const calls = [];
    client.defaults.adapter = async (config) => {
      calls.push(config);
      return {
        status: 200,
        data: { data: { employeeId: 12 } },
        headers: {},
        config,
        statusText: "",
      };
    };
    const profile = { employeeNo: "E0012", name: "홍길동" };

    await createEmployee(profile);
    await patchEmployee(12, { name: "김길동" });

    expect(calls.map(({ method, url }) => [method, url])).toEqual([
      ["post", "/employees"],
      ["patch", "/employees/12"],
    ]);
  });

  it("UT-FE-CORP-031 엑셀 양식 다운로드, 검증, 등록 API 주소와 파일을 보낸다", async () => {
    const calls = [];
    const template = new Blob(["xlsx"]);
    client.defaults.adapter = async (config) => {
      calls.push(config);
      return {
        status: 200,
        data: config.url.endsWith("template")
          ? template
          : {
              data: config.url.endsWith("/bulk/validation")
                ? {
                    totalCount: 1,
                    validCount: 1,
                    invalidCount: 0,
                    errors: [],
                  }
                : {
                    totalCount: 1,
                    successCount: 1,
                    failureCount: 0,
                    errors: [],
                  },
            },
        headers: {},
        config,
        statusText: "",
      };
    };
    const file = new File(["xlsx"], "employees.xlsx");

    await expect(downloadEmployeeExcelTemplate()).resolves.toBe(template);
    await expect(validateEmployeeExcel(file)).resolves.toEqual({
      totalCount: 1,
      validCount: 1,
      invalidCount: 0,
      errors: [],
    });
    await expect(registerEmployeesFromExcel(file)).resolves.toEqual({
      totalCount: 1,
      successCount: 1,
      failureCount: 0,
      errors: [],
    });

    expect(calls.map(({ method, url }) => [method, url])).toEqual([
      ["get", "/employees/template"],
      ["post", "/employees/bulk/validation"],
      ["post", "/employees/bulk"],
    ]);
    expect(calls[1].data.get("file")).toBe(file);
    expect(calls[2].data.get("file")).toBe(file);
  });

  it("UT-FE-CORP-020 퇴사 처리는 퇴사일을 API-CORP-006으로 보낸다", async () => {
    const calls = [];
    client.defaults.adapter = async (config) => {
      calls.push(config);
      return {
        status: 200,
        data: {
          data: {
            employeeId: 12,
            offboardingDate: "2026-12-29",
            accountId: 34,
            accountRole: "EMPLOYEE",
            closedFollowUpCaseCount: 2,
            endedAt: "2026-12-29T03:00:00Z",
          },
        },
        headers: {},
        config,
        statusText: "",
      };
    };

    await expect(resignEmployee(12, "2026-12-29")).resolves.toEqual({
      employeeId: 12,
      offboardingDate: "2026-12-29",
      accountId: 34,
      accountRole: "EMPLOYEE",
      closedFollowUpCaseCount: 2,
      endedAt: "2026-12-29T03:00:00Z",
    });

    expect(calls[0].method).toBe("post");
    expect(calls[0].url).toBe("/employees/12/offboarding");
    expect(JSON.parse(calls[0].data)).toEqual({
      offboardingDate: "2026-12-29",
    });
  });
});
