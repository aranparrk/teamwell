import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getHealthDashboard } from "../../../api/healthDashboardApi";
import DashboardPage from "./DashboardPage";

// 서버를 부르지 않고 API 결과를 직접 정한다.
vi.mock("../../../api/healthDashboardApi", () => ({
  getHealthDashboard: vi.fn(),
}));

beforeEach(() => {
  vi.mocked(getHealthDashboard).mockReset();
});

const dashboard = (overrides = {}) => ({
  assignmentCount: 120,
  notSubmittedCount: 30,
  pendingReviewCount: 8,
  needsCheckCount: 2,
  followUp: { pending: 3, inProgress: 10, completed: 5 },
  completionRate: 0.2778,
  unsentDraftCount: 4,
  unreadOver7DaysCount: 1,
  recentGuidances: [
    {
      notificationId: 1101,
      employeeName: "테스트직원일",
      title: "건강검진 사후관리 안내",
      sentAt: "2026-12-17T05:30:00Z",
      readAt: null,
    },
    {
      notificationId: 1102,
      employeeName: "테스트직원이",
      title: "건강검진 사후관리 안내",
      sentAt: "2026-12-16T05:30:00Z",
      readAt: "2026-12-17T01:00:00Z",
    },
  ],
  ...overrides,
});

const renderPage = () =>
  render(
    <MemoryRouter>
      <DashboardPage />
    </MemoryRouter>,
  );

// 숫자 카드 한 장의 글자(이름 + 값 + 단위)
const cardText = (label) => screen.getByText(label).parentElement.textContent;

describe("보건관리 대시보드 화면", () => {
  it("UT-FE-HEALTH-035 서버가 준 숫자를 카드와 해야 할 일에 보여 준다", async () => {
    vi.mocked(getHealthDashboard).mockResolvedValue(dashboard());

    renderPage();

    expect(await screen.findByText("정기검진 대상자")).toBeInTheDocument();
    expect(cardText("정기검진 대상자")).toContain("120명");
    expect(cardText("결과지 미제출")).toContain("30명");
    expect(cardText("사후관리 대상")).toContain("18명");
    expect(cardText("관리 완료율")).toContain("28%");
    expect(cardText("추출 확인 필요")).toContain("2건");
    expect(screen.getByText("검수를 기다리는 결과지 8건")).toBeInTheDocument();
    expect(
      screen.getByText("아직 보내지 않은 안내 초안 4건"),
    ).toBeInTheDocument();
    expect(
      screen.getByText("안내 후 7일이 지나도 안 읽은 직원 1건"),
    ).toBeInTheDocument();
    expect(getHealthDashboard).toHaveBeenCalledWith(new Date().getFullYear());
  });

  it("UT-FE-HEALTH-036 사후관리 대상이 없으면 관리 완료율을 %가 아닌 - 로 보여 준다", async () => {
    vi.mocked(getHealthDashboard).mockResolvedValue(
      dashboard({
        followUp: { pending: 0, inProgress: 0, completed: 0 },
        completionRate: null,
        recentGuidances: [],
      }),
    );

    renderPage();

    await screen.findByText("정기검진 대상자");
    expect(cardText("관리 완료율")).toContain("-");
    expect(cardText("관리 완료율")).not.toContain("%");
    expect(cardText("사후관리 대상")).toContain("0명");
    expect(screen.getByText("아직 보낸 안내가 없어요.")).toBeInTheDocument();
  });

  it("UT-FE-HEALTH-037 최근 안내 표에 직원 이름과 열람 여부를 보여 준다", async () => {
    vi.mocked(getHealthDashboard).mockResolvedValue(dashboard());

    renderPage();

    const table = await screen.findByRole("region", {
      name: "최근 건강관리 안내",
    });
    expect(within(table).getByText("테스트직원일")).toBeInTheDocument();
    expect(within(table).getByText("미열람")).toBeInTheDocument();
    expect(within(table).getByText("열람")).toBeInTheDocument();
  });

  it("UT-FE-HEALTH-038 검진 연도를 바꾸면 그 연도로 다시 불러온다", async () => {
    vi.mocked(getHealthDashboard).mockResolvedValue(dashboard());
    const user = userEvent.setup();
    const lastYear = new Date().getFullYear() - 1;

    renderPage();
    await screen.findByText("정기검진 대상자");
    await user.selectOptions(
      screen.getByRole("combobox", { name: "검진 연도" }),
      String(lastYear),
    );

    await waitFor(() =>
      expect(getHealthDashboard).toHaveBeenLastCalledWith(lastYear),
    );
  });

  it("UT-FE-HEALTH-039 못 불러오면 서버 문구와 다시 시도 버튼을 보여 주고 다시 시도하면 숫자를 보여 준다", async () => {
    vi.mocked(getHealthDashboard).mockRejectedValueOnce({
      response: {
        data: {
          error: { code: "FORBIDDEN", message: "접근 권한이 없습니다." },
        },
      },
    });
    vi.mocked(getHealthDashboard).mockResolvedValue(dashboard());
    const user = userEvent.setup();

    renderPage();

    expect(
      await screen.findByText("접근 권한이 없습니다."),
    ).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "다시 시도" }));
    expect(await screen.findByText("정기검진 대상자")).toBeInTheDocument();
  });
});

describe("다시 안내 링크", () => {
  it("UT-FE-HEALTH-136 고른 검진 연도의 1월 1일부터 7일 미열람만 보는 주소로 간다", async () => {
    vi.mocked(getHealthDashboard).mockResolvedValue(dashboard());

    renderPage();

    const link = await screen.findByRole("link", { name: "다시 안내" });
    expect(link).toHaveAttribute(
      "href",
      `/health/guidance?unreadOver7Days=true&from=${new Date().getFullYear()}-01-01`,
    );
  });
});
