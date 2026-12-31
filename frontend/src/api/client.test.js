import { AxiosError } from "axios";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { getAccessToken, setAccessToken } from "./accessToken";
import client, { REFRESH_PATH, setAuthHandlers } from "./client";

// 실제 서버 대신 요청을 받아 주는 가짜 adapter. 응답을 순서대로 정해 둔다.
function mockServer(handler) {
  const calls = [];
  client.defaults.adapter = async (config) => {
    calls.push({
      url: config.url,
      authorization: config.headers.Authorization,
    });
    const { status, data } = handler(config, calls.length);
    const response = { status, data, headers: {}, config, statusText: "" };
    if (status >= 400) {
      throw new AxiosError(
        "요청 실패",
        "ERR_BAD_REQUEST",
        config,
        null,
        response,
      );
    }
    return response;
  };
  return calls;
}

const UNAUTHORIZED = {
  status: 401,
  data: { error: { code: "AUTH_REQUIRED", message: "로그인이 필요합니다." } },
};

// 테스트용 가짜 로그인 응답(API-AUTH-005 모양)
function refreshed(token) {
  return {
    status: 200,
    data: { data: { accessToken: token, accountId: 1, role: "EMPLOYEE" } },
  };
}

describe("공통 Axios 인스턴스", () => {
  const originalAdapter = client.defaults.adapter;

  beforeEach(() => {
    setAccessToken(null);
    setAuthHandlers({});
  });

  afterEach(() => {
    client.defaults.adapter = originalAdapter;
  });

  it("UT-FE-COMMON-001 메모리의 토큰을 Authorization: Bearer 헤더로 붙인다", async () => {
    setAccessToken("fake-access-token");
    const calls = mockServer(() => ({ status: 200, data: {} }));

    await client.get("/employees");

    expect(calls[0].authorization).toBe("Bearer fake-access-token");
  });

  it("UT-FE-COMMON-002 401이면 토큰을 갱신하고 원래 요청을 새 토큰으로 한 번 다시 보낸다", async () => {
    setAccessToken("expired-token");
    const onRefreshed = vi.fn();
    setAuthHandlers({ onRefreshed });
    const calls = mockServer((config, count) => {
      if (config.url === REFRESH_PATH) return refreshed("new-token");
      return count === 1 ? UNAUTHORIZED : { status: 200, data: { ok: true } };
    });

    const response = await client.get("/employees");

    expect(response.data).toEqual({ ok: true });
    expect(calls.map(({ url }) => url)).toEqual([
      "/employees",
      REFRESH_PATH,
      "/employees",
    ]);
    expect(calls[2].authorization).toBe("Bearer new-token");
    expect(getAccessToken()).toBe("new-token");
    expect(onRefreshed).toHaveBeenCalledWith(
      expect.objectContaining({ accountId: 1, role: "EMPLOYEE" }),
    );
  });

  it("UT-FE-COMMON-003 동시에 여러 요청이 401이어도 갱신 요청은 한 번만 보낸다", async () => {
    setAccessToken("expired-token");
    const calls = mockServer((config) => {
      if (config.url === REFRESH_PATH) return refreshed("new-token");
      return config.headers.Authorization === "Bearer new-token"
        ? { status: 200, data: {} }
        : UNAUTHORIZED;
    });

    await Promise.all([client.get("/a"), client.get("/b"), client.get("/c")]);

    expect(calls.filter(({ url }) => url === REFRESH_PATH)).toHaveLength(1);
  });

  it("UT-FE-COMMON-004 갱신도 401이면 토큰을 지우고 로그인 실패를 알린 뒤 원래 오류를 던진다", async () => {
    setAccessToken("expired-token");
    const onAuthFailure = vi.fn();
    setAuthHandlers({ onAuthFailure });
    const calls = mockServer(() => UNAUTHORIZED);

    await expect(client.get("/employees")).rejects.toMatchObject({
      response: { status: 401 },
    });

    expect(calls.map(({ url }) => url)).toEqual(["/employees", REFRESH_PATH]);
    expect(getAccessToken()).toBeNull();
    expect(onAuthFailure).toHaveBeenCalledTimes(1);
  });

  it("UT-FE-COMMON-005 401이 아닌 오류는 갱신하지 않고 그대로 던진다", async () => {
    const calls = mockServer(() => ({
      status: 403,
      data: { error: { code: "FORBIDDEN", message: "권한이 없습니다." } },
    }));

    await expect(client.get("/ops/companies")).rejects.toMatchObject({
      response: { status: 403 },
    });
    expect(calls).toHaveLength(1);
  });

  it("UT-FE-COMMON-018 비밀번호가 틀려서 난 401이면 갱신하거나 다시 보내지 않는다", async () => {
    setAccessToken("fake-access-token");
    const calls = mockServer(() => ({
      status: 401,
      data: {
        error: {
          code: "INVALID_CREDENTIALS",
          message: "현재 비밀번호를 확인해 주세요.",
        },
      },
    }));

    await expect(client.patch("/accounts/me/password")).rejects.toMatchObject({
      response: { status: 401 },
    });

    expect(calls.map(({ url }) => url)).toEqual(["/accounts/me/password"]);
    expect(getAccessToken()).toBe("fake-access-token");
  });
});
