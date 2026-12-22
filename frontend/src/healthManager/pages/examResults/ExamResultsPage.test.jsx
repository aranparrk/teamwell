import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  getExamSubmission,
  getExamSubmissionPdf,
  getExamSubmissions,
} from "../../../api/examSubmissionApi";
import ExamResultsPage from "./ExamResultsPage";

// 서버를 부르지 않고 API 결과를 직접 정한다.
vi.mock("../../../api/examSubmissionApi", () => ({
  getExamSubmissions: vi.fn(),
  getExamSubmission: vi.fn(),
  getExamSubmissionPdf: vi.fn(),
}));

// jsdom에는 <dialog>의 showModal이 없어서 열림만 흉내 낸다.
beforeEach(() => {
  HTMLDialogElement.prototype.showModal = vi.fn(function showModal() {
    this.setAttribute("open", "");
  });
  HTMLDialogElement.prototype.close = vi.fn(function close() {
    this.removeAttribute("open");
  });
  vi.mocked(getExamSubmissions).mockReset();
  vi.mocked(getExamSubmission).mockReset();
  vi.mocked(getExamSubmissionPdf).mockReset();
});

const row = (overrides = {}) => ({
  submissionId: 501,
  assignmentId: 301,
  employeeId: 101,
  employeeNo: "TEST-0003",
  employeeName: "테스트직원일",
  department: "테스트팀",
  examYear: 2026,
  examType: "REGULAR",
  roundNo: 1,
  submittedAt: "2026-12-17T05:00:00Z",
  reviewStatus: "PENDING_REVIEW",
  needsCheck: false,
  judgments: ["GENERAL_DISEASE_SUSPECTED"],
  ...overrides,
});

const page = (items) => ({
  items,
  page: 0,
  size: 10,
  totalCount: items.length,
  totalPages: items.length ? 1 : 0,
});

const detail = (overrides = {}) => ({
  submissionId: 501,
  employee: {
    employeeId: 101,
    employeeNo: "TEST-0003",
    name: "테스트직원일",
    department: "테스트팀",
  },
  examType: "REGULAR",
  roundNo: 1,
  examinedOn: "2026-11-20",
  latest: true,
  extractionStatus: "SUCCEEDED",
  needsCheck: false,
  judgments: ["GENERAL_DISEASE_SUSPECTED"],
  items: [
    {
      itemCode: "FBS",
      itemName: "공복혈당",
      numericValue: 110,
      textValue: null,
      unit: "mg/dL",
      referenceRange: "70~99",
    },
  ],
  overallFinding: "테스트용 종합 소견",
  reviewStatus: "REJECTED",
  reviews: [
    {
      reviewId: 11,
      action: "REJECTED",
      reason: "글자를 알아볼 수 없음",
      reviewerName: "테스트보건",
      reviewedAt: "2026-12-18T01:00:00Z",
    },
  ],
  rejectionNotice: null,
  ...overrides,
});

describe("건강검진 결과 화면", () => {
  it("UT-FE-HEALTH-005 목록을 불러와 이름, 판정, 확인 상태를 표에 보여 준다", async () => {
    vi.mocked(getExamSubmissions).mockResolvedValue(page([row()]));

    render(<ExamResultsPage />);

    const table = await screen.findByRole("region", {
      name: "건강검진 결과 목록",
    });
    expect(within(table).getByText("테스트직원일")).toBeInTheDocument();
    expect(within(table).getByText("일반 질환의심")).toBeInTheDocument();
    expect(within(table).getByText("확인 대기")).toBeInTheDocument();
    expect(getExamSubmissions).toHaveBeenCalledWith(
      expect.objectContaining({ page: 0, size: 10, sort: "submittedAt,desc" }),
    );
  });

  it("UT-FE-HEALTH-006 결과가 없으면 빈 목록 안내를 보여 준다", async () => {
    vi.mocked(getExamSubmissions).mockResolvedValue(page([]));

    render(<ExamResultsPage />);

    expect(
      await screen.findByText("조건에 맞는 결과지가 없어요."),
    ).toBeInTheDocument();
  });

  it("UT-FE-HEALTH-007 목록을 못 불러오면 서버 문구와 다시 시도 버튼을 보여 준다", async () => {
    vi.mocked(getExamSubmissions).mockRejectedValueOnce({
      response: {
        data: {
          error: { code: "FORBIDDEN", message: "접근 권한이 없습니다." },
        },
      },
    });
    vi.mocked(getExamSubmissions).mockResolvedValue(page([row()]));
    const user = userEvent.setup();

    render(<ExamResultsPage />);

    expect(
      await screen.findByText("접근 권한이 없습니다."),
    ).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "다시 시도" }));
    expect(await screen.findByText("테스트직원일")).toBeInTheDocument();
  });

  it("UT-FE-HEALTH-008 확인 상태를 고르면 그 조건으로 목록을 다시 부르고 첫 쪽으로 돌아간다", async () => {
    vi.mocked(getExamSubmissions).mockResolvedValue(page([row()]));
    const user = userEvent.setup();

    render(<ExamResultsPage />);
    await screen.findByText("테스트직원일");
    await user.selectOptions(
      screen.getByRole("combobox", { name: "결과지 확인 상태" }),
      "REJECTED",
    );

    await waitFor(() =>
      expect(getExamSubmissions).toHaveBeenLastCalledWith(
        expect.objectContaining({ reviewStatus: "REJECTED", page: 0 }),
      ),
    );
  });

  it("UT-FE-HEALTH-009 이름을 누르면 상세를 한 번만 불러와 수치와 검수 이력을 보여 준다", async () => {
    vi.mocked(getExamSubmissions).mockResolvedValue(page([row()]));
    vi.mocked(getExamSubmission).mockResolvedValue(detail());
    const user = userEvent.setup();

    render(<ExamResultsPage />);
    await user.click(
      await screen.findByRole("button", { name: "테스트직원일" }),
    );

    expect(await screen.findByText("공복혈당")).toBeInTheDocument();
    expect(screen.getByText("참고치보다 높음")).toBeInTheDocument();
    expect(screen.getByText("테스트용 종합 소견")).toBeInTheDocument();
    expect(
      screen.getByText("반려 사유: 글자를 알아볼 수 없음"),
    ).toBeInTheDocument();
    expect(getExamSubmission).toHaveBeenCalledTimes(1);
    expect(getExamSubmission).toHaveBeenCalledWith(501);
  });

  it("UT-FE-HEALTH-010 상세를 못 불러오면 서버 문구를 보여 주고 결과지 내용은 보여 주지 않는다", async () => {
    vi.mocked(getExamSubmissions).mockResolvedValue(page([row()]));
    vi.mocked(getExamSubmission).mockRejectedValue({
      response: {
        data: {
          error: {
            code: "INTERNAL_ERROR",
            message: "잠시 후 다시 시도해 주세요.",
          },
        },
      },
    });
    const user = userEvent.setup();

    render(<ExamResultsPage />);
    await user.click(
      await screen.findByRole("button", { name: "테스트직원일" }),
    );

    expect(
      await screen.findByText("잠시 후 다시 시도해 주세요."),
    ).toBeInTheDocument();
    expect(screen.queryByText("공복혈당")).not.toBeInTheDocument();
  });

  it("UT-FE-HEALTH-011 PDF 내려받기가 실패하면 서버 문구를 보여 준다", async () => {
    vi.mocked(getExamSubmissions).mockResolvedValue(page([row()]));
    vi.mocked(getExamSubmission).mockResolvedValue(detail());
    vi.mocked(getExamSubmissionPdf).mockRejectedValue({
      response: {
        data: {
          error: {
            code: "INTERNAL_ERROR",
            message: "PDF 파일을 불러오지 못했습니다.",
          },
        },
      },
    });
    const user = userEvent.setup();

    render(<ExamResultsPage />);
    await user.click(
      await screen.findByRole("button", { name: "테스트직원일" }),
    );
    await user.click(
      await screen.findByRole("button", { name: "PDF 내려받기" }),
    );

    expect(
      await screen.findByText("PDF 파일을 불러오지 못했습니다."),
    ).toBeInTheDocument();
    expect(getExamSubmissionPdf).toHaveBeenCalledWith(501, true);
  });
});
