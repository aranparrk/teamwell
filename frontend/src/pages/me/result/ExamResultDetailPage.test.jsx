import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getMyExamResult } from "../../../api/myExamResultApi";
import ExamResultDetailPage from "./ExamResultDetailPage";

vi.mock("../../../api/myExamResultApi", () => ({ getMyExamResult: vi.fn() }));
vi.mock("../../../routes/usePageBreadcrumbs", () => ({
  usePageBreadcrumbs: (title) => [{ label: "TeamWell" }, { label: title }],
}));

const RESULT = {
  submissionId: 31,
  examYear: 2026,
  examType: "REGULAR",
  examinedOn: "2026-12-15",
  overallFinding: "예시 소견",
  judgments: ["NORMAL_A"],
  items: [
    {
      itemCode: "FBS",
      itemName: "공복혈당",
      numericValue: 90,
      textValue: null,
      unit: "mg/dL",
      referenceRange: "70~99",
    },
    {
      itemCode: "URINE_PROTEIN",
      itemName: "요단백",
      numericValue: null,
      textValue: "음성",
      unit: null,
      referenceRange: null,
    },
  ],
};

function renderPage() {
  render(
    <MemoryRouter initialEntries={["/me/exams/results/31"]}>
      <Routes>
        <Route path="/me/exams" element={<p>검진 결과 목록 화면</p>} />
        <Route
          path="/me/exams/results/:submissionId"
          element={<ExamResultDetailPage />}
        />
      </Routes>
    </MemoryRouter>,
  );
}

describe("ExamResultDetailPage", () => {
  beforeEach(() => {
    vi.mocked(getMyExamResult).mockReset();
  });

  it("UT-FE-EMP-045 판정·소견·검사 항목을 보여 주고 목록으로 돌아간다", async () => {
    vi.mocked(getMyExamResult).mockResolvedValue(RESULT);
    renderPage();

    expect(await screen.findByText("예시 소견")).toBeInTheDocument();
    expect(getMyExamResult).toHaveBeenCalledExactlyOnceWith("31");
    expect(screen.getByText("정상A")).toBeInTheDocument();
    expect(screen.getByText("검진일 2026-12-15")).toBeInTheDocument();
    expect(
      screen.getByRole("row", { name: "공복혈당 90 mg/dL 70~99" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("row", { name: "요단백 음성 -" }),
    ).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "목록으로" }));
    expect(screen.getByText("검진 결과 목록 화면")).toBeInTheDocument();
  });

  it("UT-FE-EMP-046 볼 수 없는 결과면 서버 문구를, 소견·항목이 비면 없다는 안내를 보여 준다", async () => {
    vi.mocked(getMyExamResult)
      .mockRejectedValueOnce({
        response: { data: { error: { message: "예시 오류 문구" } } },
      })
      .mockResolvedValueOnce({ ...RESULT, overallFinding: null, items: [] });
    renderPage();

    expect(await screen.findByText("예시 오류 문구")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "다시 시도" }));
    expect(
      await screen.findByText("결과지에 적힌 종합 소견이 없어요."),
    ).toBeInTheDocument();
    expect(screen.getByText("등록된 검사 항목이 없어요.")).toBeInTheDocument();
  });
});
