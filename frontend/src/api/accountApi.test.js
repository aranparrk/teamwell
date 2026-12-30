import { afterEach, describe, expect, it } from "vitest";
import client from "./client";
import { transferCompanyAdmin } from "./accountApi";

const originalAdapter = client.defaults.adapter;

describe("계정 권한 API 함수", () => {
  afterEach(() => {
    client.defaults.adapter = originalAdapter;
  });

  it("UT-FE-CORP-022 후임 계정 ID로 body 없는 API-CORP-011 요청을 보낸다", async () => {
    const calls = [];
    client.defaults.adapter = async (config) => {
      calls.push(config);
      return {
        status: 200,
        data: {
          data: {
            successorAccountId: 12,
            successorRole: "COMPANY_ADMIN",
            previousAdminAccountId: 11,
            previousAdminRole: "EMPLOYEE",
            transferredAt: "2026-12-30T03:00:00Z",
          },
        },
        headers: {},
        config,
        statusText: "",
      };
    };

    await expect(transferCompanyAdmin(12)).resolves.toEqual({
      successorAccountId: 12,
      successorRole: "COMPANY_ADMIN",
      previousAdminAccountId: 11,
      previousAdminRole: "EMPLOYEE",
      transferredAt: "2026-12-30T03:00:00Z",
    });

    expect(calls[0].method).toBe("post");
    expect(calls[0].url).toBe("/accounts/12/admin-transfer");
    expect(calls[0].data).toBeUndefined();
  });
});
