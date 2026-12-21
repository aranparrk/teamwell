import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getAccessToken, setAccessToken } from "../api/accessToken";
import { logout } from "../api/authApi";
import { refreshAccessToken } from "../api/client";
import { useAuth } from "./AuthContext";
import AuthProvider from "./AuthProvider";

// 서버를 부르지 않는다. 처음 열 때의 갱신은 "로그인 안 한 상태"로 끝나게 한다.
vi.mock("../api/authApi", () => ({ logout: vi.fn() }));
vi.mock("../api/client", () => ({
  refreshAccessToken: vi.fn(),
  setAuthHandlers: vi.fn(),
}));

function Probe() {
  const { status, signIn, signOut } = useAuth();
  return (
    <>
      <p>상태: {status}</p>
      <button
        onClick={() =>
          signIn({
            accessToken: "fake-access-token",
            accountId: 1,
            role: "EMPLOYEE",
          })
        }
      >
        로그인
      </button>
      <button onClick={() => signOut()}>로그아웃</button>
    </>
  );
}

async function renderSignedIn() {
  render(
    <AuthProvider>
      <Probe />
    </AuthProvider>,
  );
  await screen.findByText("상태: anonymous");
  const user = userEvent.setup();
  await user.click(screen.getByRole("button", { name: "로그인" }));
  expect(screen.getByText("상태: authenticated")).toBeInTheDocument();
  return user;
}

describe("AuthProvider signOut", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    setAccessToken(null);
    refreshAccessToken.mockRejectedValue(new Error("쿠키 없음"));
  });

  it("UT-FE-AUTH-003 로그아웃하면 로그아웃 API를 부르고 토큰과 로그인 상태를 지운다", async () => {
    logout.mockResolvedValue();
    const user = await renderSignedIn();

    await user.click(screen.getByRole("button", { name: "로그아웃" }));

    await waitFor(() =>
      expect(screen.getByText("상태: anonymous")).toBeInTheDocument(),
    );
    expect(logout).toHaveBeenCalledTimes(1);
    expect(getAccessToken()).toBeNull();
  });

  it("UT-FE-AUTH-004 로그아웃 API가 실패해도 화면에서는 로그아웃하고 실패를 콘솔에 남긴다", async () => {
    logout.mockRejectedValue(new Error("Network Error"));
    const consoleError = vi
      .spyOn(console, "error")
      .mockImplementation(() => {});
    const user = await renderSignedIn();

    await user.click(screen.getByRole("button", { name: "로그아웃" }));

    await waitFor(() =>
      expect(screen.getByText("상태: anonymous")).toBeInTheDocument(),
    );
    expect(getAccessToken()).toBeNull();
    expect(consoleError).toHaveBeenCalled();
    consoleError.mockRestore();
  });
});
