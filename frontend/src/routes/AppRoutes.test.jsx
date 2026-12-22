import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getMe } from "../api/authApi";
import { getExamSubmissions } from "../api/examSubmissionApi";
import { AuthContext } from "../auth/AuthContext";
import ThemeProvider from "../theme/ThemeProvider";
import AppRoutes from "./AppRoutes";

// 서버를 부르지 않고 API 결과를 직접 정한다.
vi.mock("../api/authApi", () => ({ getMe: vi.fn() }));
vi.mock("../api/examSubmissionApi", () => ({
  getExamSubmissions: vi.fn(),
  getExamSubmission: vi.fn(),
  getExamSubmissionPdf: vi.fn(),
}));

function renderAt(path) {
  render(
    <ThemeProvider>
      <AuthContext.Provider
        value={{
          status: "authenticated",
          account: { accountId: 2, role: "HEALTH_MANAGER" },
          signIn() {},
          signOut: async () => {},
        }}
      >
        <MemoryRouter initialEntries={[path]}>
          <AppRoutes />
        </MemoryRouter>
      </AuthContext.Provider>
    </ThemeProvider>,
  );
}

describe("보건 담당자 라우트", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    getMe.mockResolvedValue({
      email: "health@teamwell.test",
      name: "테스트보건",
    });
    getExamSubmissions.mockResolvedValue({
      items: [],
      page: 0,
      size: 10,
      totalCount: 0,
      totalPages: 0,
    });
  });

  it("UT-FE-HEALTH-012 /health/exam-results는 빈 화면 자리가 아니라 검진 결과 화면을 연다", async () => {
    renderAt("/health/exam-results");

    expect(
      await screen.findByText("조건에 맞는 결과지가 없어요."),
    ).toBeInTheDocument();
    expect(getExamSubmissions).toHaveBeenCalled();
  });
});
