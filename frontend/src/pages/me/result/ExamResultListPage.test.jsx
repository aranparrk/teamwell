import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getMyExamResults } from "../../../api/myExamResultApi";
import ExamResultListPage from "./ExamResultListPage";

vi.mock("../../../api/myExamResultApi", () => ({
  getMyExamResults: vi.fn(),
  getMyPreviousExamResults: vi.fn(),
}));
vi.mock("../../../routes/usePageBreadcrumbs", () => ({
  usePageBreadcrumbs: (title) => [{ label: "TeamWell" }, { label: title }],
}));

const ITEM = {
  submissionId: 31,
  examYear: 2026,
  examType: "REGULAR",
  examinedOn: "2026-12-15",
  judgments: ["NORMAL_B", "UNDER_TREATMENT"],
};

function renderPage() {
  render(
    <MemoryRouter initialEntries={["/me/exams"]}>
      <Routes>
        <Route path="/me/exams" element={<ExamResultListPage />} />
        <Route
          path="/me/exams/results/31"
          element={<p>검진 결과 상세 화면</p>}
        />
      </Routes>
    </MemoryRouter>,
  );
}

describe("ExamResultListPage", () => {
  beforeEach(() => {
    vi.mocked(getMyExamResults).mockReset();
  });

  it("UT-FE-EMP-042 검진 이름·검진일·판정을 보여 주고 상세로 이동한다", async () => {
    vi.mocked(getMyExamResults).mockResolvedValue({
      items: [
        ITEM,
        { ...ITEM, submissionId: 32, examinedOn: null, judgments: [] },
      ],
      totalPages: 1,
    });
    renderPage();

    expect(await screen.findAllByText("2026년 정기검진")).toHaveLength(2);
    expect(screen.getByText("2026-12-15")).toBeInTheDocument();
    expect(screen.getByText("정상B(경계)")).toBeInTheDocument();
    expect(screen.getByText("유질환자")).toBeInTheDocument();
    expect(screen.getByText("확인되지 않음")).toBeInTheDocument();
    expect(screen.getByText("판정 없음")).toBeInTheDocument();
    await userEvent.click(
      screen.getByRole("button", {
        name: "2026년 정기검진 (2026-12-15) 결과 보기",
      }),
    );
    expect(screen.getByText("검진 결과 상세 화면")).toBeInTheDocument();
  });

  it("UT-FE-EMP-043 승인된 결과가 없으면 빈 상태를, 실패하면 서버 문구를 보여 준다", async () => {
    vi.mocked(getMyExamResults)
      .mockRejectedValueOnce({
        response: { data: { error: { message: "예시 오류 문구" } } },
      })
      .mockResolvedValueOnce({ items: [], totalPages: 0 });
    renderPage();

    expect(await screen.findByText("예시 오류 문구")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "다시 시도" }));
    expect(
      await screen.findByText("아직 볼 수 있는 검진 결과가 없어요."),
    ).toBeInTheDocument();
  });

  it("UT-FE-EMP-044 다음 쪽을 누르면 서버의 0부터 세는 쪽 번호로 다시 조회한다", async () => {
    vi.mocked(getMyExamResults).mockResolvedValue({
      items: [ITEM],
      totalPages: 2,
    });
    renderPage();

    await userEvent.click(
      await screen.findByRole("button", { name: "2페이지" }),
    );
    await screen.findByText("2026-12-15");
    expect(getMyExamResults).toHaveBeenLastCalledWith({ page: 1, size: 10 });
  });
});
