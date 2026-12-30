import { render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getCorpDashboard } from "../../api/corpDashboardApi";
import CorpDashboardPage from "./CorpDashboardPage";

vi.mock("../../api/corpDashboardApi", () => ({ getCorpDashboard: vi.fn() }));

beforeEach(() => {
  vi.mocked(getCorpDashboard).mockReset();
});

const dashboard = (overrides = {}) => ({
  assignmentCount: 120,
  completedCount: 78,
  notExaminedCount: 30,
  pendingConfirmationCount: 12,
  completionRate: 0.65,
  dueSoonNotExamined: [
    {
      assignmentId: 501,
      employeeNo: "E0001",
      employeeName: "테스트직원일",
      dueOn: "2026-12-31",
    },
  ],
  recentNotifications: [
    {
      notificationId: 1101,
      title: "정기검진 안내",
      deliveryStatus: "SENT",
      attemptedAt: "2026-12-30T03:00:00Z",
    },
    {
      notificationId: 1102,
      title: "미수검 안내",
      deliveryStatus: "FAILED",
      attemptedAt: "2026-12-29T03:00:00Z",
    },
  ],
  ...overrides,
});

function renderPage() {
  return render(
    <MemoryRouter>
      <CorpDashboardPage />
    </MemoryRouter>,
  );
}

describe("기업 인사 담당자 대시보드", () => {
  it("수검 현황, 확인 대기 인원, 완료율, 마감 임박 직원과 최근 발송 결과를 보여준다", async () => {
    vi.mocked(getCorpDashboard).mockResolvedValue(dashboard());

    renderPage();

    expect(await screen.findByText("올해 검진 대상자")).toBeInTheDocument();
    expect(
      screen.getByRole("heading", { name: "올해 검진 대상자" }).parentElement,
    ).toHaveTextContent("120명");
    expect(
      screen.getByRole("heading", { name: "수검 완료" }).parentElement,
    ).toHaveTextContent("78명");
    expect(
      screen.getByRole("heading", { name: "미수검" }).parentElement,
    ).toHaveTextContent("30명");
    expect(screen.getByText("수검 확인 대기 12명")).toBeInTheDocument();
    expect(
      screen.getByRole("img", { name: "검진 완료율 65%" }),
    ).toHaveTextContent("65%");

    const dueSoon = screen.getByRole("region", {
      name: "검진 마감 임박 미수검자",
    });
    expect(within(dueSoon).getByText("테스트직원일")).toBeInTheDocument();
    expect(screen.getByText("발송 완료")).toBeInTheDocument();
    expect(screen.getByText("발송 실패")).toBeInTheDocument();
    expect(screen.getAllByRole("link", { name: "전체보기" })).toHaveLength(2);
    expect(
      screen.getAllByRole("link", { name: "전체보기" })[0],
    ).toHaveAttribute("href", "/corp/notifications");
  });

  it("대상자가 없으면 완료율을 -로 표시하고 마감 임박 미수검자 없음을 안내한다", async () => {
    vi.mocked(getCorpDashboard).mockResolvedValue(
      dashboard({
        assignmentCount: 0,
        completedCount: 0,
        notExaminedCount: 0,
        pendingConfirmationCount: 0,
        completionRate: null,
        dueSoonNotExamined: [],
        recentNotifications: [],
      }),
    );

    renderPage();

    expect(
      await screen.findByRole("img", { name: "검진 완료율 대상 없음" }),
    ).toHaveTextContent("-");
    expect(
      screen.getByText("마감이 임박한 미수검자가 없어요."),
    ).toBeInTheDocument();
    expect(
      screen.getByText("최근 알림 발송 내역이 없어요."),
    ).toBeInTheDocument();
  });
});
