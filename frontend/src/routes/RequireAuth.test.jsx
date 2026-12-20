import { render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router";
import { describe, expect, it } from "vitest";
import { AuthContext } from "../auth/AuthContext";
import { ROLES } from "../auth/roles";
import RequireAuth from "./RequireAuth";

// 로그인 상태를 직접 정해서 보호 라우트만 시험한다.
function renderAt(path, auth) {
  return render(
    <AuthContext.Provider value={{ signIn() {}, signOut() {}, ...auth }}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/login" element={<p>로그인 화면</p>} />
          <Route path="/me" element={<p>내 건강 화면</p>} />
          <Route
            element={<RequireAuth allowedRoles={[ROLES.HEALTH_MANAGER]} />}
          >
            <Route path="/health" element={<p>보건 화면</p>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </AuthContext.Provider>,
  );
}

describe("보호 라우트", () => {
  it("UT-FE-COMMON-008 로그인하지 않았으면 로그인 화면으로 보낸다", () => {
    renderAt("/health", { status: "anonymous", account: null });

    expect(screen.getByText("로그인 화면")).toBeInTheDocument();
  });

  it("UT-FE-COMMON-009 허용된 역할이면 화면을 보여 준다", () => {
    renderAt("/health", {
      status: "authenticated",
      account: { accountId: 3, role: ROLES.HEALTH_MANAGER },
    });

    expect(screen.getByText("보건 화면")).toBeInTheDocument();
  });

  it("UT-FE-COMMON-010 역할이 맞지 않으면 그 역할의 첫 화면으로 보낸다", () => {
    renderAt("/health", {
      status: "authenticated",
      account: { accountId: 4, role: ROLES.EMPLOYEE },
    });

    expect(screen.getByText("내 건강 화면")).toBeInTheDocument();
  });
});
