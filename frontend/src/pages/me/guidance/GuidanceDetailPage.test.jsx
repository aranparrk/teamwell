import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { getMyConsultations } from "../../../api/myConsultationApi";
import {
  getMyFollowUpGuidance,
  updateChecklistItem,
} from "../../../api/myFollowUpGuidanceApi";
import { markNotificationRead } from "../../../api/notificationApi";
import GuidanceDetailPage from "./GuidanceDetailPage";

vi.mock("../../../api/myFollowUpGuidanceApi", () => ({
  getMyFollowUpGuidance: vi.fn(),
  updateChecklistItem: vi.fn(),
}));
vi.mock("../../../api/myConsultationApi", () => ({
  getMyConsultations: vi.fn(),
}));
vi.mock("../../../api/notificationApi", () => ({
  markNotificationRead: vi.fn(),
}));
vi.mock("../../../routes/usePageBreadcrumbs", () => ({
  usePageBreadcrumbs: (title) => [{ label: "TeamWell" }, { label: title }],
}));

const GUIDANCE = {
  notificationId: 55,
  caseId: 7,
  caseStatus: "IN_PROGRESS",
  title: "사후관리 안내(가짜)",
  body: "예시 본문",
  sentAt: "2026-12-10T00:00:00Z",
  checklistItems: [
    { itemId: 101, sortOrder: 1, text: "병원 예약하기", completedAt: null },
    {
      itemId: 102,
      sortOrder: 2,
      text: "확진검사 받기",
      completedAt: "2026-12-11T00:00:00Z",
    },
  ],
};

function renderPage() {
  render(
    <MemoryRouter initialEntries={["/me/guidance/55"]}>
      <Routes>
        <Route
          path="/me/guidance/:notificationId"
          element={<GuidanceDetailPage />}
        />
      </Routes>
    </MemoryRouter>,
  );
}

describe("GuidanceDetailPage", () => {
  beforeEach(() => {
    vi.mocked(getMyFollowUpGuidance).mockReset().mockResolvedValue(GUIDANCE);
    vi.mocked(getMyConsultations).mockReset().mockResolvedValue({ items: [] });
    vi.mocked(updateChecklistItem).mockReset();
    vi.mocked(markNotificationRead).mockReset().mockResolvedValue({});
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("UT-FE-EMP-031 본문과 체크리스트를 보여 주고 읽음 처리를 부른다", async () => {
    renderPage();

    expect(await screen.findByText("예시 본문")).toBeInTheDocument();
    expect(screen.getByLabelText("병원 예약하기")).not.toBeChecked();
    expect(screen.getByLabelText("확진검사 받기")).toBeChecked();
    expect(screen.getByText("2개 중 1개 완료")).toBeInTheDocument();
    expect(markNotificationRead).toHaveBeenCalledWith("55");
  });

  it("UT-FE-EMP-032 항목을 체크하면 저장하고 완료 수를 바꾼다", async () => {
    vi.mocked(updateChecklistItem).mockResolvedValue({
      itemId: 101,
      completedAt: "2026-12-12T00:00:00Z",
    });
    renderPage();

    await userEvent.click(await screen.findByLabelText("병원 예약하기"));

    expect(updateChecklistItem).toHaveBeenCalledWith(101, true);
    expect(await screen.findByText("2개 중 2개 완료")).toBeInTheDocument();
    expect(screen.getByLabelText("병원 예약하기")).toBeChecked();
  });

  it("UT-FE-EMP-033 그사이 사후관리가 끝났으면 서버 문구를 보여 주고 체크를 막는다", async () => {
    vi.mocked(updateChecklistItem).mockRejectedValue({
      response: {
        data: { error: { code: "INVALID_STATE", message: "예시 종료 문구" } },
      },
    });
    renderPage();
    const checkbox = await screen.findByLabelText("병원 예약하기");
    vi.mocked(getMyFollowUpGuidance).mockResolvedValue({
      ...GUIDANCE,
      caseStatus: "COMPLETED",
    });

    await userEvent.click(checkbox);

    expect(await screen.findByText("예시 종료 문구")).toBeInTheDocument();
    await waitFor(() =>
      expect(screen.getByLabelText("병원 예약하기")).toBeDisabled(),
    );
    expect(screen.getByText("관리 완료")).toBeInTheDocument();
  });

  it("UT-FE-EMP-034 읽음 처리에 실패해도 안내는 그대로 보인다", async () => {
    const consoleError = vi.spyOn(console, "error").mockReturnValue(undefined);
    vi.mocked(markNotificationRead).mockRejectedValue(new Error("예시 실패"));
    renderPage();

    expect(await screen.findByText("예시 본문")).toBeInTheDocument();
    await waitFor(() => expect(consoleError).toHaveBeenCalled());
    expect(screen.getByText("예시 본문")).toBeInTheDocument();
  });

  it("UT-FE-EMP-035 실천 항목이 없으면 없다고 알리고, 조회에 실패하면 서버 문구를 보여 준다", async () => {
    vi.mocked(getMyFollowUpGuidance)
      .mockRejectedValueOnce({
        response: { data: { error: { message: "예시 오류 문구" } } },
      })
      .mockResolvedValueOnce({ ...GUIDANCE, checklistItems: [] });
    renderPage();

    expect(await screen.findByText("예시 오류 문구")).toBeInTheDocument();
    expect(markNotificationRead).not.toHaveBeenCalled();
    await userEvent.click(screen.getByRole("button", { name: "다시 시도" }));
    expect(
      await screen.findByText("이 안내에는 실천 항목이 없어요."),
    ).toBeInTheDocument();
  });
});
