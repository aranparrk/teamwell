import { cleanup, render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getMe } from "../api/authApi";
import { AuthContext } from "../auth/AuthContext";
import ThemeProvider from "../theme/ThemeProvider";
import AppShell from "./AppShell";

// 서버를 부르지 않고 내 정보 API 결과를 직접 정한다.
vi.mock("../api/notificationApi", () => ({
  getNotifications: vi.fn(async () => ({
    items: [],
    totalCount: 0,
    totalPages: 0,
  })),
}));
vi.mock("../api/notificationSocket", () => ({
  connectNotifications: vi.fn(() => () => {}),
}));
vi.mock("../api/authApi", () => ({ getMe: vi.fn() }));

function renderShell(account) {
  render(
    <ThemeProvider>
      <AuthContext.Provider
        value={{
          status: "authenticated",
          account,
          signIn() {},
          signOut: async () => {},
        }}
      >
        <MemoryRouter initialEntries={["/me"]}>
          <Routes>
            <Route path="/me" element={<AppShell area="me" />}>
              <Route index element={<p>내 건강 화면</p>} />
            </Route>
          </Routes>
        </MemoryRouter>
      </AuthContext.Provider>
    </ThemeProvider>,
  );
}

describe("AppShell", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it("UT-FE-AUTH-005 내 정보 API로 받은 이름을 헤더에 보여 준다", async () => {
    getMe.mockResolvedValue({
      accountId: 3,
      email: "employee1@teamwell.test",
      role: "EMPLOYEE",
      name: "테스트직원일",
    });

    renderShell({ accountId: 3, role: "EMPLOYEE" });

    expect(await screen.findByText("테스트직원일")).toBeInTheDocument();
    expect(getMe).toHaveBeenCalledTimes(1);
  });

  it("UT-FE-AUTH-006 운영자처럼 이름이 없으면 이메일을 보여 준다", async () => {
    getMe.mockResolvedValue({
      accountId: 1,
      email: "operator@teamwell.test",
      role: "OPERATOR",
      name: null,
    });

    renderShell({ accountId: 1, role: "OPERATOR" });

    expect(
      await screen.findByText("operator@teamwell.test"),
    ).toBeInTheDocument();
  });

  it("UT-FE-COMMON-028 임직원 헤더에는 종이 있고 운영자 헤더에는 없다", async () => {
    getMe.mockResolvedValue({ email: "employee1@teamwell.test", name: null });
    renderShell({ accountId: 3, role: "EMPLOYEE" });
    expect(
      await screen.findByRole("button", { name: "알림" }),
    ).toBeInTheDocument();
    cleanup();

    renderShell({ accountId: 1, role: "OPERATOR" });
    await screen.findByText("employee1@teamwell.test");
    expect(
      screen.queryByRole("button", { name: "알림" }),
    ).not.toBeInTheDocument();
  });
});
