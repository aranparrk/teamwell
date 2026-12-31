import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getMe } from "../api/authApi";
import { getExamSubmissions } from "../api/examSubmissionApi";
import { getFollowUpDrafts } from "../api/followUpDraftApi";
import { getFollowUpCases, getFollowUpCandidates } from "../api/followUpApi";
import { getHealthDashboard } from "../api/healthDashboardApi";
import { getCorpDashboard } from "../api/corpDashboardApi";
import { getCorpExamAssignments } from "../api/examAssignmentApi";
import {
  getCorpExamReminderHistory,
  sendCorpExamReminders,
} from "../api/corpExamReminderApi";
import { AuthContext } from "../auth/AuthContext";
import ThemeProvider from "../theme/ThemeProvider";
import AppRoutes from "./AppRoutes";

// 서버를 부르지 않고 API 결과를 직접 정한다.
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
vi.mock("../api/examSubmissionApi", () => ({
  getExamSubmissions: vi.fn(),
  getExamSubmission: vi.fn(),
  getExamSubmissionPdf: vi.fn(),
}));
vi.mock("../api/healthDashboardApi", () => ({ getHealthDashboard: vi.fn() }));
vi.mock("../api/corpDashboardApi", () => ({ getCorpDashboard: vi.fn() }));
vi.mock("../api/examAssignmentApi", () => ({
  getCorpExamAssignments: vi.fn(),
}));
vi.mock("../api/corpExamReminderApi", () => ({
  getCorpExamReminderHistory: vi.fn(),
  sendCorpExamReminders: vi.fn(),
}));
vi.mock("../api/followUpDraftApi", () => ({
  getFollowUpDrafts: vi.fn(),
  getFollowUpDraft: vi.fn(),
  updateFollowUpDraft: vi.fn(),
  sendFollowUpGuidance: vi.fn(),
  createFollowUpDraft: vi.fn(),
}));
vi.mock("../api/followUpApi", () => ({
  getFollowUpCases: vi.fn(),
  getFollowUpCandidates: vi.fn(),
}));

function renderAt(path, role = "HEALTH_MANAGER") {
  render(
    <ThemeProvider>
      <AuthContext.Provider
        value={{
          status: "authenticated",
          account: { accountId: 2, role },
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
    getHealthDashboard.mockResolvedValue({
      assignmentCount: 0,
      notSubmittedCount: 0,
      pendingReviewCount: 0,
      needsCheckCount: 0,
      followUp: { pending: 0, inProgress: 0, completed: 0 },
      completionRate: null,
      unsentDraftCount: 0,
      unreadOver7DaysCount: 0,
      recentGuidances: [],
    });
    getCorpDashboard.mockResolvedValue({
      examYear: 2026,
      totalEmployeeCount: 0,
      examTargetCount: 0,
      completedCount: 0,
      notExaminedCount: 0,
      pendingConfirmationCount: 0,
      completionRate: null,
      excludedCount: 0,
      dueSoon: [],
      recentNotifications: [],
    });
    getCorpExamAssignments.mockResolvedValue({
      items: [],
      page: 0,
      size: 20,
      totalCount: 0,
      totalPages: 0,
    });
    getCorpExamReminderHistory.mockResolvedValue({
      items: [],
      page: 0,
      size: 10,
      totalCount: 0,
      totalPages: 0,
    });
    sendCorpExamReminders.mockResolvedValue({
      requestedCount: 0,
      sentCount: 0,
      failedCount: 0,
    });
    getFollowUpCases.mockResolvedValue({
      counts: { pending: 0, inProgress: 0, completed: 0 },
      items: [],
      page: 0,
      size: 10,
      totalCount: 0,
      totalPages: 0,
    });
    getFollowUpCandidates.mockResolvedValue({
      items: [],
      page: 0,
      size: 10,
      totalCount: 0,
      totalPages: 0,
    });
    getFollowUpDrafts.mockResolvedValue({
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

  it("UT-FE-HEALTH-051 /health는 빈 화면 자리가 아니라 보건관리 대시보드를 연다", async () => {
    renderAt("/health");

    expect(await screen.findByText("정기검진 대상자")).toBeInTheDocument();
    expect(getHealthDashboard).toHaveBeenCalled();
  });

  it("UT-FE-HEALTH-052 /health/follow-up-cases는 빈 화면 자리가 아니라 사후관리 대상자 화면을 연다", async () => {
    renderAt("/health/follow-up-cases");

    expect(
      await screen.findByText("조건에 맞는 대상자가 없어요."),
    ).toBeInTheDocument();
    expect(getFollowUpCases).toHaveBeenCalled();
    expect(getFollowUpCandidates).toHaveBeenCalled();
  });

  it("UT-FE-HEALTH-075 /health/ai-reviews는 빈 화면 자리가 아니라 AI 분석 및 검토 화면을 연다", async () => {
    renderAt("/health/ai-reviews");

    expect(
      await screen.findByText("아직 검토할 안내 초안이 없어요."),
    ).toBeInTheDocument();
    expect(getFollowUpDrafts).toHaveBeenCalledWith({
      unsent: true,
      page: 0,
      size: 10,
    });
  });

  it("UT-FE-CORP-026 /corp에서 인사 담당자 대시보드를 연다", async () => {
    renderAt("/corp", "COMPANY_ADMIN");

    expect(await screen.findByText("올해 검진 대상자")).toBeInTheDocument();
    expect(getCorpDashboard).toHaveBeenCalledOnce();
  });

  it("UT-FE-CORP-030 /corp/notifications에서 검진 독려 이력을 연다", async () => {
    renderAt("/corp/notifications", "COMPANY_ADMIN");

    expect(
      await screen.findByText("검진 독려 발송 이력이 없어요."),
    ).toBeInTheDocument();
    expect(getCorpExamAssignments).toHaveBeenCalledOnce();
    expect(getCorpExamReminderHistory).toHaveBeenCalledOnce();
  });

  it("UT-FE-CORP-033 /corp/employees/upload에서 임직원 엑셀 일괄 등록 화면을 연다", async () => {
    renderAt("/corp/employees/upload", "COMPANY_ADMIN");

    expect(
      await screen.findByRole("heading", { name: "임직원 엑셀 일괄 등록" }),
    ).toBeInTheDocument();
  });
});
