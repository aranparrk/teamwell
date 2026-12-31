import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getMyFollowUpGuidances } from "../../../api/myFollowUpGuidanceApi";
import GuidanceListPage from "./GuidanceListPage";

vi.mock("../../../api/myFollowUpGuidanceApi", () => ({
  getMyFollowUpGuidances: vi.fn(),
}));
vi.mock("../../../routes/usePageBreadcrumbs", () => ({
  usePageBreadcrumbs: (title) => [{ label: "TeamWell" }, { label: title }],
}));

const ITEM = {
  notificationId: 55,
  caseId: 7,
  title: "사후관리 안내(가짜)",
  caseStatus: "IN_PROGRESS",
  sentAt: "2026-12-10T00:00:00Z",
  readAt: null,
  checklistTotal: 3,
  checklistCompleted: 2,
};

function renderPage() {
  render(
    <MemoryRouter initialEntries={["/me/guidance"]}>
      <Routes>
        <Route path="/me/guidance" element={<GuidanceListPage />} />
        <Route
          path="/me/guidance/:notificationId"
          element={<p>안내 상세 화면</p>}
        />
      </Routes>
    </MemoryRouter>,
  );
}

describe("GuidanceListPage", () => {
  beforeEach(() => {
    vi.mocked(getMyFollowUpGuidances).mockReset();
  });

  it("UT-FE-EMP-028 받은 안내의 시각·확인 여부·실천 항목 수를 보여 주고 상세로 이동한다", async () => {
    vi.mocked(getMyFollowUpGuidances).mockResolvedValue({
      items: [ITEM],
      totalPages: 1,
    });
    renderPage();

    expect(await screen.findByText("사후관리 안내(가짜)")).toBeInTheDocument();
    expect(screen.getByText("2026-12-10 09:00")).toBeInTheDocument();
    expect(screen.getByText("확인 전")).toBeInTheDocument();
    expect(screen.getByText("3개 중 2개 완료")).toBeInTheDocument();
    expect(screen.getByText("관리 중")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: /보기$/ }));
    expect(screen.getByText("안내 상세 화면")).toBeInTheDocument();
  });

  it("UT-FE-EMP-029 받은 안내가 없으면 빈 상태를, 실패하면 서버 문구를 보여 준다", async () => {
    vi.mocked(getMyFollowUpGuidances)
      .mockRejectedValueOnce({
        response: { data: { error: { message: "예시 오류 문구" } } },
      })
      .mockResolvedValueOnce({ items: [], totalPages: 0 });
    renderPage();

    expect(await screen.findByText("예시 오류 문구")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "다시 시도" }));
    expect(await screen.findByText("받은 안내가 없어요.")).toBeInTheDocument();
  });

  it("UT-FE-EMP-030 다음 쪽을 누르면 서버의 0부터 세는 쪽 번호로 다시 조회한다", async () => {
    vi.mocked(getMyFollowUpGuidances).mockResolvedValue({
      items: [ITEM],
      totalPages: 2,
    });
    renderPage();

    await userEvent.click(
      await screen.findByRole("button", { name: "2페이지" }),
    );
    await screen.findByText("사후관리 안내(가짜)");
    expect(getMyFollowUpGuidances).toHaveBeenLastCalledWith({ page: 1 });
  });
});
