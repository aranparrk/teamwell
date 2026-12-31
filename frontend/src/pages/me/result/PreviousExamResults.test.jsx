import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  getMyExamResult,
  getMyExamResults,
  getMyPreviousExamResults,
} from "../../../api/myExamResultApi";
import ExamResultDetailPage from "./ExamResultDetailPage";
import ExamResultListPage from "./ExamResultListPage";

vi.mock("../../../api/myExamResultApi", () => ({
  getMyExamResult: vi.fn(),
  getMyExamResults: vi.fn(),
  getMyPreviousExamResults: vi.fn(),
}));
vi.mock("../../../routes/usePageBreadcrumbs", () => ({
  usePageBreadcrumbs: (title) => [{ label: "TeamWell" }, { label: title }],
}));

const ITEM = {
  submissionId: 8,
  companyName: "(주)예시",
  // 한국 시각으로는 2025-07-01이다.
  employmentEndedAt: "2025-06-30T15:00:00Z",
  examYear: 2024,
  examinedOn: "2024-10-02",
  judgments: ["NORMAL_A"],
};

function renderPage(path = "/me/exams") {
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/me/exams" element={<ExamResultListPage />} />
        <Route
          path="/me/exams/results/:submissionId"
          element={<ExamResultDetailPage />}
        />
      </Routes>
    </MemoryRouter>,
  );
}

describe("PreviousExamResults", () => {
  beforeEach(() => {
    vi.mocked(getMyExamResult).mockReset();
    vi.mocked(getMyExamResults).mockReset();
    vi.mocked(getMyPreviousExamResults).mockReset();
    vi.mocked(getMyExamResults).mockResolvedValue({ items: [], totalPages: 0 });
  });

  it("UT-FE-EMP-071 이전 직장 탭을 열 때만 조회하고 회사·종료일·검진일·판정을 보여 준다", async () => {
    vi.mocked(getMyPreviousExamResults).mockResolvedValue({
      items: [ITEM],
      totalPages: 1,
    });
    renderPage();

    await screen.findByText("아직 볼 수 있는 검진 결과가 없어요.");
    expect(getMyPreviousExamResults).not.toHaveBeenCalled();
    await userEvent.click(screen.getByRole("tab", { name: "이전 직장" }));

    expect(
      await screen.findByRole("cell", { name: "(주)예시" }),
    ).toBeInTheDocument();
    expect(getMyPreviousExamResults).toHaveBeenCalledExactlyOnceWith({
      page: 0,
      size: 10,
    });
    expect(screen.getByText("2025-07-01")).toBeInTheDocument();
    expect(screen.getByText("2024년")).toBeInTheDocument();
    expect(screen.getByText("2024-10-02")).toBeInTheDocument();
    expect(screen.getByText("정상A")).toBeInTheDocument();
  });

  it("UT-FE-EMP-072 이전 직장 결과의 상세를 보고 목록으로 가면 이전 직장 탭으로 돌아온다", async () => {
    vi.mocked(getMyPreviousExamResults).mockResolvedValue({
      items: [ITEM],
      totalPages: 1,
    });
    vi.mocked(getMyExamResult).mockResolvedValue({
      ...ITEM,
      examType: "REGULAR",
      overallFinding: "예시 소견",
      items: [],
    });
    renderPage("/me/exams?tab=previous");

    await userEvent.click(
      await screen.findByRole("button", {
        name: "(주)예시 2024년 검진 (2024-10-02) 결과 보기",
      }),
    );
    expect(await screen.findByText("예시 소견")).toBeInTheDocument();
    expect(getMyExamResult).toHaveBeenCalledExactlyOnceWith("8");
    await userEvent.click(screen.getByRole("button", { name: "목록으로" }));

    expect(screen.getByRole("tab", { name: "이전 직장" })).toHaveAttribute(
      "aria-selected",
      "true",
    );
    expect(getMyExamResults).not.toHaveBeenCalled();
  });

  it("UT-FE-EMP-073 이전 직장 조회에 실패하면 서버 문구를, 결과가 없으면 빈 상태를 보여 준다", async () => {
    vi.mocked(getMyPreviousExamResults)
      .mockRejectedValueOnce({
        response: { data: { error: { message: "예시 오류 문구" } } },
      })
      .mockResolvedValueOnce({ items: [], totalPages: 0 });
    renderPage("/me/exams?tab=previous");

    expect(await screen.findByText("예시 오류 문구")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "다시 시도" }));
    expect(
      await screen.findByText("이전 직장의 검진 결과가 없어요."),
    ).toBeInTheDocument();
  });
});
