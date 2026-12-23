import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  getExamSubmissions,
  getExamSubmissionStatus,
} from "../../../api/myExamSubmissionApi";
import SubmissionHistoryPage from "./SubmissionHistoryPage";

vi.mock("../../../api/myExamSubmissionApi", () => ({
  getExamSubmissions: vi.fn(),
  getExamSubmissionStatus: vi.fn(),
}));
vi.mock("../../../routes/usePageBreadcrumbs", () => ({
  usePageBreadcrumbs: (title) => [{ label: "TeamWell" }, { label: title }],
}));

const ITEM = {
  submissionId: 31,
  originalFilename: "가짜.pdf",
  submittedAt: "2026-12-17T07:40:00Z",
  extractionStatus: "SUCCEEDED",
  reviewStatus: "REJECTED",
};

function mockHistory(review, extractionStatus = "SUCCEEDED") {
  vi.mocked(getExamSubmissions).mockResolvedValue({
    items: [{ ...ITEM, reviewStatus: review.status }],
  });
  vi.mocked(getExamSubmissionStatus).mockResolvedValue({
    extraction: { status: extractionStatus },
    review,
  });
}

function renderPage() {
  render(
    <MemoryRouter initialEntries={["/me/exams/12/submissions"]}>
      <Routes>
        <Route
          path="/me/exams/:assignmentId/submissions"
          element={<SubmissionHistoryPage />}
        />
        <Route
          path="/me/exams/:assignmentId/submit"
          element={<p>결과지 제출 화면</p>}
        />
      </Routes>
    </MemoryRouter>,
  );
}

describe("SubmissionHistoryPage", () => {
  beforeEach(() => {
    vi.mocked(getExamSubmissions).mockReset();
    vi.mocked(getExamSubmissionStatus).mockReset();
  });

  it("UT-FE-EMP-022 반려면 사유를 보여 주고 다시 제출하기로 이동한다", async () => {
    mockHistory({
      status: "REJECTED",
      lastAction: "REJECTED",
      reason: "2페이지 누락",
    });
    renderPage();

    expect(await screen.findByText(/2페이지 누락/)).toBeInTheDocument();
    expect(screen.getByText("2026-12-17 16:40")).toBeInTheDocument();
    await userEvent.click(
      screen.getByRole("button", { name: "다시 제출하기" }),
    );
    expect(screen.getByText("결과지 제출 화면")).toBeInTheDocument();
  });

  it("UT-FE-EMP-023 승인 취소는 검수 대기로 보여 주고 취소 사유를 알린다", async () => {
    mockHistory({
      status: "PENDING_REVIEW",
      lastAction: "APPROVAL_REVOKED",
      reason: "예시 사유",
    });
    renderPage();

    expect(await screen.findByText(/검수 완료가 취소되어/)).toBeInTheDocument();
    expect(screen.getByText(/취소 사유: /)).toHaveTextContent("예시 사유");
    expect(
      screen.queryByRole("button", { name: "다시 제출하기" }),
    ).not.toBeInTheDocument();
  });

  it("UT-FE-EMP-024 제출이 없으면 빈 상태를 보여 주고 상태는 조회하지 않는다", async () => {
    vi.mocked(getExamSubmissions).mockResolvedValue({ items: [] });
    renderPage();

    expect(
      await screen.findByText("아직 낸 결과지가 없어요."),
    ).toBeInTheDocument();
    expect(getExamSubmissionStatus).not.toHaveBeenCalled();
  });

  it("UT-FE-EMP-025 조회에 실패하면 서버 문구와 다시 시도를 보여 준다", async () => {
    vi.mocked(getExamSubmissions).mockRejectedValue({
      response: { data: { error: { message: "예시 오류 문구" } } },
    });
    renderPage();

    expect(await screen.findByText("예시 오류 문구")).toBeInTheDocument();
  });

  it("UT-FE-EMP-026 추출에 실패하면 담당자가 직접 확인한다고 알리고 재제출 버튼은 숨긴다", async () => {
    mockHistory(
      { status: "PENDING_REVIEW", lastAction: null, reason: null },
      "FAILED",
    );
    renderPage();

    expect(
      await screen.findByText(/자동으로 읽지 못했어요/),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "다시 제출하기" }),
    ).not.toBeInTheDocument();
  });
});
