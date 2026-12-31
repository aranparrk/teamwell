import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getMyDashboard } from "../../api/myDashboardApi";
import MyHealthSummary from "./MyHealthSummary";

vi.mock("../../api/myDashboardApi", () => ({ getMyDashboard: vi.fn() }));

const SAMPLE = {
  currentExam: {
    assignmentId: 12,
    attendanceStatus: "NOT_EXAMINED",
    dueOn: "2026-12-31",
  },
  followUp: { activeCaseCount: 1, checklistTotal: 3, checklistCompleted: 2 },
  nextConsultation: {
    id: 3,
    scheduledAt: "2026-12-28T05:00:00Z",
    location: "본사 3층 보건실",
  },
  unreadNotificationCount: 4,
};

const EMPTY = {
  currentExam: null,
  followUp: { activeCaseCount: 0, checklistTotal: 0, checklistCompleted: 0 },
  nextConsultation: null,
  unreadNotificationCount: 0,
};

describe("MyHealthSummary", () => {
  beforeEach(() => {
    vi.mocked(getMyDashboard).mockReset();
  });

  it("UT-FE-EMP-037 검진·사후관리·상담·알림 요약을 카드 네 개로 보여 준다", async () => {
    vi.mocked(getMyDashboard).mockResolvedValue(SAMPLE);
    render(<MyHealthSummary />);

    expect(await screen.findByText("미수검")).toBeInTheDocument();
    expect(screen.getByText("제출 기한 2026-12-31")).toBeInTheDocument();
    expect(screen.getByText("실천 항목 3개 중 2개 완료")).toBeInTheDocument();
    // UTC 05:00은 한국 시각 14:00이다.
    expect(screen.getByText("2026-12-28 14:00")).toBeInTheDocument();
    expect(screen.getByText("본사 3층 보건실")).toBeInTheDocument();
    expect(
      screen.getByText("아직 확인하지 않은 알림이 있어요."),
    ).toBeInTheDocument();
    expect(screen.getByText("4")).toBeInTheDocument();
  });

  it("UT-FE-EMP-038 데이터가 없으면 0건과 없다는 안내를 보여 준다", async () => {
    vi.mocked(getMyDashboard).mockResolvedValue(EMPTY);
    render(<MyHealthSummary />);

    expect(
      await screen.findByText("올해 정기검진 일정이 없어요."),
    ).toBeInTheDocument();
    expect(
      screen.getByText("진행 중인 사후관리가 없어요."),
    ).toBeInTheDocument();
    expect(screen.getByText("예정된 상담이 없어요.")).toBeInTheDocument();
    expect(screen.getByText("모든 알림을 확인했어요.")).toBeInTheDocument();
    expect(screen.getAllByText("0")).toHaveLength(2);
  });

  it("UT-FE-EMP-039 불러오기에 실패하면 오류를 알리고 다시 시도할 수 있다", async () => {
    vi.mocked(getMyDashboard)
      .mockRejectedValueOnce(new Error("network"))
      .mockResolvedValueOnce(SAMPLE);
    render(<MyHealthSummary />);

    expect(
      await screen.findByText("내 건강 요약을 불러오지 못했어요."),
    ).toBeInTheDocument();

    await userEvent.click(screen.getByRole("button", { name: "다시 시도" }));

    expect(await screen.findByText("미수검")).toBeInTheDocument();
  });
});
