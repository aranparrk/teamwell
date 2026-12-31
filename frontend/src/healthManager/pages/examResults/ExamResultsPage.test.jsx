import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  getExamSubmission,
  getExamSubmissionPdf,
  getExamSubmissions,
  reviewExamSubmission,
} from "../../../api/examSubmissionApi";
import ExamResultsPage from "./ExamResultsPage";

// 서버를 부르지 않고 API 결과를 직접 정한다.
vi.mock("../../../api/examSubmissionApi", () => ({
  getExamSubmissions: vi.fn(),
  getExamSubmission: vi.fn(),
  getExamSubmissionPdf: vi.fn(),
  reviewExamSubmission: vi.fn(),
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
  vi.mocked(reviewExamSubmission).mockReset();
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

  it("UT-FE-HEALTH-011 결과지 내려받기가 실패하면 서버 문구를 보여 준다", async () => {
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
      await screen.findByRole("button", { name: "결과지 내려받기" }),
    );

    expect(
      await screen.findByText("PDF 파일을 불러오지 못했습니다."),
    ).toBeInTheDocument();
    expect(getExamSubmissionPdf).toHaveBeenCalledWith(501, true);
  });

  describe("검수 처리", () => {
    // 검수 대기이고 내 결과지가 아닌 상세를 열어 둔다.
    async function openPending(detailOverrides = {}) {
      vi.mocked(getExamSubmissions).mockResolvedValue(page([row()]));
      vi.mocked(getExamSubmission).mockResolvedValue(
        detail({
          reviewStatus: "PENDING_REVIEW",
          reviews: [],
          ownRecord: false,
          followUpCaseId: null,
          ...detailOverrides,
        }),
      );
      const user = userEvent.setup();
      render(<ExamResultsPage />);
      await user.click(
        await screen.findByRole("button", { name: "테스트직원일" }),
      );
      await screen.findByRole("button", { name: "승인" });
      return user;
    }

    it("UT-FE-HEALTH-015 검수 대기 결과지는 승인하면 처리하고 상세를 다시 불러와 결과를 알려 준다", async () => {
      const user = await openPending();
      vi.mocked(reviewExamSubmission).mockResolvedValue({});
      vi.mocked(getExamSubmission).mockResolvedValue(
        detail({ reviewStatus: "APPROVED", ownRecord: false }),
      );

      await user.click(screen.getByRole("button", { name: "승인" }));

      expect(reviewExamSubmission).toHaveBeenCalledWith(501, {
        action: "APPROVED",
      });
      expect(
        await screen.findByText("승인했어요. 직원에게 알림은 가지 않아요."),
      ).toBeInTheDocument();
      expect(getExamSubmission).toHaveBeenCalledTimes(2);
      expect(getExamSubmissions).toHaveBeenCalledTimes(2);
    });

    it("UT-FE-HEALTH-016 서버 답이 오기 전에는 버튼이 눌리지 않아 두 번 보내지 않는다", async () => {
      const user = await openPending();
      let finish;
      vi.mocked(reviewExamSubmission).mockReturnValue(
        new Promise((resolve) => {
          finish = resolve;
        }),
      );

      await user.click(screen.getByRole("button", { name: "승인" }));

      expect(screen.getByRole("button", { name: "승인" })).toBeDisabled();
      expect(screen.getByRole("button", { name: "반려" })).toBeDisabled();
      await user.click(screen.getByRole("button", { name: "승인" }));
      expect(reviewExamSubmission).toHaveBeenCalledTimes(1);
      finish({});
    });

    it("UT-FE-HEALTH-017 반려는 자주 쓰는 사유를 고르면 문장이 채워지고, 사유를 보내며 알림 안내를 보여 준다", async () => {
      const user = await openPending();
      vi.mocked(reviewExamSubmission).mockResolvedValue({});

      await user.click(screen.getByRole("button", { name: "반려" }));
      await user.selectOptions(
        screen.getByRole("combobox", { name: "자주 쓰는 반려 사유" }),
        "UNREADABLE",
      );
      const reasonBox = screen.getByRole("textbox", { name: /반려 사유/ });
      expect(reasonBox).toHaveValue(
        "글자를 읽을 수 없습니다(흐림·잘림). 선명한 결과지를 다시 제출해 주세요.",
      );
      await user.type(reasonBox, " 추가 안내");
      await user.click(screen.getByRole("button", { name: "반려하기" }));

      expect(reviewExamSubmission).toHaveBeenCalledWith(501, {
        action: "REJECTED",
        reason:
          "글자를 읽을 수 없습니다(흐림·잘림). 선명한 결과지를 다시 제출해 주세요. 추가 안내",
      });
      expect(
        await screen.findByText("반려했어요. 직원에게 반려 알림을 보냈어요."),
      ).toBeInTheDocument();
    });

    it("UT-FE-HEALTH-018 사유가 비어 있으면 서버를 부르지 않고 입력 안내를 보여 주며 공백뿐인 사유도 막는다", async () => {
      const user = await openPending();

      await user.click(screen.getByRole("button", { name: "반려" }));
      await user.click(screen.getByRole("button", { name: "반려하기" }));
      expect(await screen.findByText("사유를 입력해 주세요.")).toBeVisible();

      await user.type(
        screen.getByRole("textbox", { name: /반려 사유/ }),
        "   ",
      );
      await user.click(screen.getByRole("button", { name: "반려하기" }));

      expect(reviewExamSubmission).not.toHaveBeenCalled();
    });

    it("UT-FE-HEALTH-019 사유 칸은 500자까지만 받는다", async () => {
      const user = await openPending();

      await user.click(screen.getByRole("button", { name: "반려" }));

      expect(
        screen.getByRole("textbox", { name: /반려 사유/ }),
      ).toHaveAttribute("maxlength", "500");
    });

    it("UT-FE-HEALTH-020 승인된 결과지는 사유를 적어 승인을 취소할 수 있다", async () => {
      const user = await openPending({
        reviewStatus: "APPROVED",
        reviews: [
          {
            reviewId: 11,
            action: "APPROVED",
            reason: null,
            reviewerName: "테스트보건",
            reviewedAt: "2026-12-18T01:00:00Z",
            examInfoManuallyEntered: false,
          },
        ],
      });
      vi.mocked(reviewExamSubmission).mockResolvedValue({});
      expect(screen.getByRole("button", { name: "승인" })).toBeDisabled();

      await user.click(screen.getByRole("button", { name: "승인 취소" }));
      await user.type(
        screen.getByRole("textbox", { name: /승인 취소 사유/ }),
        "재확인이 필요해요",
      );
      await user.click(screen.getByRole("button", { name: "승인 취소하기" }));

      expect(reviewExamSubmission).toHaveBeenCalledWith(501, {
        action: "APPROVAL_REVOKED",
        reason: "재확인이 필요해요",
      });
    });

    it("UT-FE-HEALTH-021 사후관리 대상으로 지정된 결과지는 승인 취소 버튼이 꺼지고 이유를 알려 준다", async () => {
      await openPending({ reviewStatus: "APPROVED", followUpCaseId: 701 });

      expect(screen.getByRole("button", { name: "승인 취소" })).toBeDisabled();
      expect(
        screen.getByText(
          "사후관리 대상으로 지정된 뒤에는 승인을 취소할 수 없어요.",
        ),
      ).toBeInTheDocument();
    });

    it("UT-FE-HEALTH-022 다른 보건 담당자가 있으면 본인 결과지는 세 버튼이 모두 꺼진다", async () => {
      await openPending({ ownRecord: true, selfHandlingBlocked: true });

      for (const name of ["승인", "반려", "승인 취소"]) {
        expect(screen.getByRole("button", { name })).toBeDisabled();
      }
      expect(
        screen.getByText(
          "다른 보건 담당자가 있어 본인의 결과지는 직접 처리할 수 없어요.",
        ),
      ).toBeInTheDocument();
    });

    it("UT-FE-HEALTH-023 이미 반려했거나 다시 제출 전의 결과지는 처리 버튼이 모두 꺼진다", async () => {
      await openPending({ reviewStatus: "REJECTED" });

      for (const name of ["승인", "반려", "승인 취소"]) {
        expect(screen.getByRole("button", { name })).toBeDisabled();
      }
    });

    it("UT-FE-HEALTH-024 검진일과 판정을 못 읽었으면 입력 없이 승인할 수 없고, 입력하면 함께 보낸다", async () => {
      const user = await openPending({
        examinedOn: null,
        judgments: [],
        needsCheck: true,
      });
      vi.mocked(reviewExamSubmission).mockResolvedValue({});

      await user.click(screen.getByRole("button", { name: "승인" }));
      expect(
        await screen.findByText(
          "검진일을 읽지 못했어요. 원본을 보고 입력하거나 반려해 주세요.",
        ),
      ).toBeVisible();
      expect(reviewExamSubmission).not.toHaveBeenCalled();

      await user.type(screen.getByLabelText(/검진일/), "2026-10-05");
      await user.click(screen.getByRole("button", { name: "승인" }));
      expect(
        await screen.findByText(
          "판정을 읽지 못했어요. 원본을 보고 고르거나 반려해 주세요.",
        ),
      ).toBeVisible();

      await user.click(screen.getByRole("checkbox", { name: "정상A" }));
      await user.click(screen.getByRole("checkbox", { name: "유질환자" }));
      await user.click(screen.getByRole("button", { name: "승인" }));

      expect(reviewExamSubmission).toHaveBeenCalledWith(501, {
        action: "APPROVED",
        examinedOn: "2026-10-05",
        judgments: ["NORMAL_A", "UNDER_TREATMENT"],
      });
    });

    it("UT-FE-HEALTH-025 이미 읽힌 값은 입력 칸을 보여 주지 않고 보내지도 않는다", async () => {
      await openPending();

      expect(screen.queryByLabelText(/검진일/)).not.toBeInTheDocument();
      expect(
        screen.queryByRole("checkbox", { name: "정상A" }),
      ).not.toBeInTheDocument();
    });

    it("UT-FE-HEALTH-026 처리에 실패하면 서버 문구를 보여 주고 버튼을 다시 쓸 수 있다", async () => {
      const user = await openPending();
      vi.mocked(reviewExamSubmission).mockRejectedValue({
        response: {
          data: {
            error: {
              code: "INVALID_STATE",
              message: "검수 대기 상태의 결과지만 승인·반려할 수 있습니다.",
            },
          },
        },
      });

      await user.click(screen.getByRole("button", { name: "승인" }));

      expect(
        await screen.findByText(
          "검수 대기 상태의 결과지만 승인·반려할 수 있습니다.",
        ),
      ).toBeInTheDocument();
      expect(screen.getByRole("button", { name: "승인" })).toBeEnabled();
      expect(getExamSubmission).toHaveBeenCalledTimes(1);
    });

    it("UT-FE-HEALTH-027 직접 입력으로 승인한 이력에는 직접 입력 표시가 붙는다", async () => {
      await openPending({
        reviewStatus: "APPROVED",
        followUpCaseId: 701,
        reviews: [
          {
            reviewId: 12,
            action: "APPROVED",
            reason: null,
            reviewerName: "테스트보건",
            reviewedAt: "2026-12-18T01:00:00Z",
            examInfoManuallyEntered: true,
          },
        ],
      });

      expect(screen.getByText(/검진일·판정 직접 입력/)).toBeInTheDocument();
    });

    it("UT-FE-HEALTH-122 추출 코드마다 이유를 알려 주고, 값이 비었으면 그 안내도 함께 보여 준다", async () => {
      const user = await openPending({
        extractionStatus: "FAILED",
        extractionErrorCode: "OCR_DISABLED",
        examinedOn: null,
        judgments: [],
        needsCheck: true,
      });
      const emptyNotice = /검진일이나 판정을 기계가 읽지 못했어요/;
      expect(
        screen.getByText(/사진으로 된 결과지라 자동으로 읽지 못했어요/),
      ).toBeInTheDocument();
      expect(screen.queryByText(emptyNotice)).not.toBeInTheDocument();
      expect(
        screen.queryByText(/결과지 글자를 읽지 못했어요/),
      ).not.toBeInTheDocument();

      const cases = [
        ["SUCCEEDED", "NAME_MISMATCH", /이름이 직원 이름과 달라요/],
        ["SUCCEEDED", "NAME_NOT_FOUND", /이름을 읽지 못했어요/],
        ["FAILED", "ENCRYPTED_PDF", /비밀번호가 걸린 결과지라/],
        ["FAILED", "TIMEOUT", /원본을 확인해 주세요/],
      ];
      for (const [extractionStatus, extractionErrorCode, message] of cases) {
        vi.mocked(getExamSubmission).mockResolvedValue(
          detail({
            reviewStatus: "PENDING_REVIEW",
            ownRecord: false,
            extractionStatus,
            extractionErrorCode,
            judgments: [],
            needsCheck: true,
          }),
        );
        await user.click(screen.getByRole("button", { name: "테스트직원일" }));

        expect(await screen.findByText(message)).toBeInTheDocument();
        // 이름 안내는 읽기에 성공한 것이라, 빈 값 안내를 함께 보여 준다.
        expect(screen.queryAllByText(emptyNotice)).toHaveLength(
          extractionStatus === "SUCCEEDED" ? 1 : 0,
        );
      }
    });

    it("UT-FE-HEALTH-123 읽은 값을 고치면 바꾼 값만 보낸다", async () => {
      const user = await openPending({
        judgments: ["NORMAL_A", "UNDER_TREATMENT"],
      });
      vi.mocked(reviewExamSubmission).mockResolvedValue({});

      await user.click(screen.getByRole("button", { name: "읽은 값 고치기" }));
      expect(screen.getByLabelText(/검진일/)).toHaveValue("2026-11-20");
      expect(screen.getByRole("checkbox", { name: "정상A" })).toBeChecked();
      // 뺐다가 다시 골라 순서만 바꾼 것은 바꾸지 않은 것이다.
      await user.click(screen.getByRole("checkbox", { name: "정상A" }));
      await user.click(screen.getByRole("checkbox", { name: "정상A" }));
      await user.clear(screen.getByLabelText(/검진일/));
      await user.type(screen.getByLabelText(/검진일/), "2026-11-19");
      await user.click(screen.getByRole("button", { name: "승인" }));

      expect(reviewExamSubmission).toHaveBeenCalledWith(501, {
        action: "APPROVED",
        examinedOn: "2026-11-19",
      });
    });

    it("UT-FE-HEALTH-124 판정을 모두 지우면 승인되지 않는다", async () => {
      const user = await openPending();

      await user.click(screen.getByRole("button", { name: "읽은 값 고치기" }));
      await user.click(screen.getByRole("checkbox", { name: "일반 질환의심" }));
      await user.click(screen.getByRole("button", { name: "승인" }));

      expect(
        await screen.findByText("판정을 모두 지운 채로는 승인할 수 없어요."),
      ).toBeVisible();
      expect(reviewExamSubmission).not.toHaveBeenCalled();
    });

    it("읽은 값을 고치다 취소하면 고치던 값을 버리고 입력 칸을 닫는다", async () => {
      const user = await openPending();
      vi.mocked(reviewExamSubmission).mockResolvedValue({});

      await user.click(screen.getByRole("button", { name: "읽은 값 고치기" }));
      await user.clear(screen.getByLabelText(/검진일/));
      await user.click(screen.getByRole("checkbox", { name: "일반 질환의심" }));
      await user.click(screen.getByRole("button", { name: "승인" }));
      await user.click(screen.getByRole("button", { name: "취소" }));

      expect(screen.queryByLabelText(/검진일/)).not.toBeInTheDocument();
      expect(screen.queryByRole("checkbox")).not.toBeInTheDocument();
      expect(screen.queryByText(/승인할 수 없어요/)).not.toBeInTheDocument();
      expect(
        screen.queryByRole("button", { name: "취소" }),
      ).not.toBeInTheDocument();

      await user.click(screen.getByRole("button", { name: "읽은 값 고치기" }));
      expect(screen.getByLabelText(/검진일/)).toHaveValue("2026-11-20");
      expect(
        screen.getByRole("checkbox", { name: "일반 질환의심" }),
      ).toBeChecked();

      await user.click(screen.getByRole("button", { name: "취소" }));
      await user.click(screen.getByRole("button", { name: "승인" }));
      expect(reviewExamSubmission).toHaveBeenCalledWith(501, {
        action: "APPROVED",
      });
    });
  });
});
