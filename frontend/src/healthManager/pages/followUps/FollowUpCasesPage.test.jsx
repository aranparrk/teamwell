import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  createFollowUpCase,
  getFollowUpCandidates,
  getFollowUpCase,
  getFollowUpCases,
} from "../../../api/followUpApi";
import { createFollowUpDraft } from "../../../api/followUpDraftApi";
import FollowUpCasesPage from "./FollowUpCasesPage";

// 서버를 부르지 않고 API 결과를 직접 정한다.
vi.mock("../../../api/followUpApi", () => ({
  getFollowUpCandidates: vi.fn(),
  createFollowUpCase: vi.fn(),
  getFollowUpCases: vi.fn(),
  getFollowUpCase: vi.fn(),
}));

vi.mock("../../../api/followUpDraftApi", () => ({
  createFollowUpDraft: vi.fn(),
}));

// jsdom에는 <dialog>의 showModal이 없어서 열림만 흉내 낸다.
beforeEach(() => {
  HTMLDialogElement.prototype.showModal = vi.fn(function showModal() {
    this.setAttribute("open", "");
  });
  HTMLDialogElement.prototype.close = vi.fn(function close() {
    this.removeAttribute("open");
  });
  vi.mocked(getFollowUpCandidates).mockReset();
  vi.mocked(createFollowUpCase).mockReset();
  vi.mocked(getFollowUpCases).mockReset();
  vi.mocked(getFollowUpCase).mockReset();
  vi.mocked(createFollowUpDraft).mockReset();
  vi.mocked(getFollowUpCases).mockResolvedValue(casePage([caseRow()]));
  vi.mocked(getFollowUpCandidates).mockResolvedValue(
    candidatePage([candidate()]),
  );
});

const caseRow = (overrides = {}) => ({
  caseId: 901,
  employeeName: "테스트직원일",
  employeeNo: "TEST-0003",
  department: "테스트팀",
  judgments: ["GENERAL_DISEASE_SUSPECTED"],
  status: "IN_PROGRESS",
  closureReason: null,
  designatedAt: "2026-12-17T05:20:00Z",
  lastSentAt: "2026-12-17T05:30:00Z",
  additionalExamDueOn: "2027-01-18",
  additionalExamReviewStatus: null,
  ...overrides,
});

const casePage = (items) => ({
  counts: { pending: 1, inProgress: 2, completed: 3 },
  items,
  page: 0,
  size: 10,
  totalCount: items.length,
  totalPages: items.length ? 1 : 0,
});

const candidate = (overrides = {}) => ({
  submissionId: 501,
  assignmentId: 301,
  employeeName: "테스트직원이",
  employeeNo: "TEST-0004",
  department: "영업팀",
  judgments: ["HYPERTENSION_DIABETES_DYSLIPIDEMIA_SUSPECTED"],
  approvedAt: "2026-12-17T05:10:00Z",
  ...overrides,
});

const candidatePage = (items) => ({
  items,
  page: 0,
  size: 10,
  totalCount: items.length,
  totalPages: items.length ? 1 : 0,
});

const caseDetail = (overrides = {}) => ({
  caseId: 901,
  submissionId: 501,
  status: "IN_PROGRESS",
  closureReason: null,
  closureNote: null,
  designationReason: "테스트 지정 사유",
  designatedAt: "2026-12-17T05:20:00Z",
  completedAt: null,
  canceledAt: null,
  designatedByName: "테스트보건",
  assignedToName: "테스트보건",
  employee: {
    employeeId: 101,
    employeeNo: "TEST-0003",
    name: "테스트직원일",
    department: "테스트팀",
  },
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
  drafts: [
    {
      draftId: 1001,
      createdAt: "2026-12-17T05:25:00Z",
      reviewedAt: "2026-12-17T05:28:00Z",
      sent: true,
    },
  ],
  guidances: [
    {
      notificationId: 1101,
      title: "건강검진 사후관리 안내",
      deliveryStatus: "SENT",
      sentAt: "2026-12-17T05:30:00Z",
      readAt: null,
    },
  ],
  additionalExams: [
    {
      assignmentId: 302,
      roundNo: 1,
      dueOn: "2027-01-18",
      submissionId: null,
      reviewStatus: null,
    },
  ],
  consultations: [
    {
      consultationId: 1,
      scheduledAt: "2026-12-24T05:00:00Z",
      location: "테스트 상담실",
      completedAt: null,
      canceledAt: null,
    },
  ],
  checklistItems: [
    { itemId: 1, sortOrder: 1, itemText: "병원 예약하기", completedAt: null },
  ],
  ownRecord: false,
  ...overrides,
});

const serverError = (status, code, message) => ({
  response: { status, data: { error: { code, message } } },
});

const casesTable = () =>
  screen.findByRole("region", { name: "사후관리 대상자 목록" });

describe("사후관리 대상자 화면", () => {
  it("UT-FE-HEALTH-040 대상자 목록과 상태별 인원을 보여 준다", async () => {
    render(<FollowUpCasesPage />, { wrapper: MemoryRouter });

    const table = await casesTable();
    expect(within(table).getByText("테스트직원일")).toBeInTheDocument();
    expect(within(table).getByText("일반 질환의심")).toBeInTheDocument();
    expect(within(table).getByText("관리 중")).toBeInTheDocument();
    expect(screen.getByText("전체 대상자").parentElement.textContent).toContain(
      "6명",
    );
    expect(getFollowUpCases).toHaveBeenCalledWith(
      expect.objectContaining({
        examYear: new Date().getFullYear(),
        page: 0,
        size: 10,
      }),
    );
  });

  it("UT-FE-HEALTH-041 진행 상태를 고르면 그 조건으로 목록을 다시 부르고 첫 쪽으로 돌아간다", async () => {
    const user = userEvent.setup();

    render(<FollowUpCasesPage />, { wrapper: MemoryRouter });
    await casesTable();
    await user.selectOptions(
      screen.getByRole("combobox", { name: "진행 상태" }),
      "CANCELED",
    );

    await waitFor(() =>
      expect(getFollowUpCases).toHaveBeenLastCalledWith(
        expect.objectContaining({ status: "CANCELED", page: 0 }),
      ),
    );
  });

  it("UT-FE-HEALTH-042 이름을 누르면 상세를 한 번만 불러와 지정 정보와 안내·추가검진·상담·체크리스트를 보여 준다", async () => {
    vi.mocked(getFollowUpCase).mockResolvedValue(caseDetail());
    const user = userEvent.setup();

    render(<FollowUpCasesPage />, { wrapper: MemoryRouter });
    await user.click(
      await screen.findByRole("button", { name: "테스트직원일" }),
    );

    expect(
      await screen.findByText("지정 사유: 테스트 지정 사유"),
    ).toBeInTheDocument();
    expect(screen.getByText("공복혈당")).toBeInTheDocument();
    expect(screen.getByText("테스트용 종합 소견")).toBeInTheDocument();
    expect(screen.getByText("건강검진 사후관리 안내")).toBeInTheDocument();
    expect(screen.getByText("1회차")).toBeInTheDocument();
    expect(screen.getByText(/테스트 상담실/)).toBeInTheDocument();
    expect(screen.getByText(/병원 예약하기/)).toBeInTheDocument();
    expect(getFollowUpCase).toHaveBeenCalledTimes(1);
    expect(getFollowUpCase).toHaveBeenCalledWith(901);
  });

  it("UT-FE-HEALTH-043 상세를 못 불러오면 서버 문구를 보여 주고 지정 정보는 보여 주지 않는다", async () => {
    vi.mocked(getFollowUpCase).mockRejectedValue(
      serverError(500, "INTERNAL_ERROR", "잠시 후 다시 시도해 주세요."),
    );
    const user = userEvent.setup();

    render(<FollowUpCasesPage />, { wrapper: MemoryRouter });
    await user.click(
      await screen.findByRole("button", { name: "테스트직원일" }),
    );

    expect(
      await screen.findByText("잠시 후 다시 시도해 주세요."),
    ).toBeInTheDocument();
    expect(screen.queryByText(/지정 사유/)).not.toBeInTheDocument();
  });

  it("UT-FE-HEALTH-044 목록을 못 불러오면 서버 문구와 다시 시도 버튼을 보여 준다", async () => {
    vi.mocked(getFollowUpCases).mockRejectedValueOnce(
      serverError(403, "FORBIDDEN", "접근 권한이 없습니다."),
    );
    const user = userEvent.setup();

    render(<FollowUpCasesPage />, { wrapper: MemoryRouter });

    expect(
      await screen.findByText("접근 권한이 없습니다."),
    ).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "다시 시도" }));
    expect(await screen.findByText("테스트직원일")).toBeInTheDocument();
  });
});

describe("사후관리 후보와 지정", () => {
  const openCandidates = async (user) => {
    await user.click(screen.getByRole("tab", { name: "지정 후보" }));
    return screen.findByRole("region", { name: "사후관리 후보 목록" });
  };

  it("UT-FE-HEALTH-045 지정 후보 탭에 후보와 판정을 보여 준다", async () => {
    const user = userEvent.setup();

    render(<FollowUpCasesPage />, { wrapper: MemoryRouter });
    const table = await openCandidates(user);

    expect(within(table).getByText("테스트직원이")).toBeInTheDocument();
    expect(
      within(table).getByText("고혈압·당뇨병 질환의심"),
    ).toBeInTheDocument();
    expect(getFollowUpCandidates).toHaveBeenCalledWith(
      expect.objectContaining({ page: 0, size: 10 }),
    );
  });

  it("UT-FE-HEALTH-046 후보가 없으면 빈 목록 안내를 보여 준다", async () => {
    vi.mocked(getFollowUpCandidates).mockResolvedValue(candidatePage([]));
    const user = userEvent.setup();

    render(<FollowUpCasesPage />, { wrapper: MemoryRouter });
    await openCandidates(user);

    expect(
      await screen.findByText("지금 사후관리 대상으로 지정할 후보가 없어요."),
    ).toBeInTheDocument();
  });

  it("UT-FE-HEALTH-047 지정 사유를 비워 두면 서버를 부르지 않고 입력 안내를 보여 준다", async () => {
    const user = userEvent.setup();

    render(<FollowUpCasesPage />, { wrapper: MemoryRouter });
    await openCandidates(user);
    await user.click(
      screen.getByRole("button", {
        name: "테스트직원이 사후관리 대상으로 지정",
      }),
    );
    await user.type(screen.getByRole("textbox", { name: /지정 사유/ }), "   ");
    await user.click(screen.getByRole("button", { name: "지정하기" }));

    expect(
      await screen.findByText("지정 사유를 입력해 주세요."),
    ).toBeInTheDocument();
    expect(createFollowUpCase).not.toHaveBeenCalled();
  });

  it("UT-FE-HEALTH-048 사유를 적고 지정하면 결과지 번호와 사유를 보내고 완료 안내와 함께 대상자 탭으로 돌아온다", async () => {
    vi.mocked(createFollowUpCase).mockResolvedValue({
      caseId: 902,
      status: "PENDING",
      designatedAt: "2026-12-17T05:20:00Z",
    });
    const user = userEvent.setup();

    render(<FollowUpCasesPage />, { wrapper: MemoryRouter });
    await openCandidates(user);
    await user.click(
      screen.getByRole("button", {
        name: "테스트직원이 사후관리 대상으로 지정",
      }),
    );
    await user.type(
      screen.getByRole("textbox", { name: /지정 사유/ }),
      " 공복혈당 질환의심 ",
    );
    await user.click(screen.getByRole("button", { name: "지정하기" }));

    expect(
      await screen.findByText("테스트직원이님을 사후관리 대상으로 지정했어요."),
    ).toBeInTheDocument();
    expect(createFollowUpCase).toHaveBeenCalledTimes(1);
    expect(createFollowUpCase).toHaveBeenCalledWith({
      submissionId: 501,
      designationReason: "공복혈당 질환의심",
    });
    expect(
      screen.getByRole("tab", { name: "사후관리 대상자" }),
    ).toHaveAttribute("aria-selected", "true");
    // 두 목록을 다시 받아 지정한 직원이 후보에서 빠지고 대상자에 들어오게 한다.
    await waitFor(() => expect(getFollowUpCases).toHaveBeenCalledTimes(2));
    expect(getFollowUpCandidates).toHaveBeenCalledTimes(2);
  });

  it("UT-FE-HEALTH-049 이미 지정된 후보면 서버 문구를 보여 주고 창을 닫을 때 후보를 다시 받는다", async () => {
    vi.mocked(createFollowUpCase).mockRejectedValue(
      serverError(
        409,
        "DUPLICATE_RESOURCE",
        "이미 사후관리 대상으로 지정된 검진 건입니다.",
      ),
    );
    const user = userEvent.setup();

    render(<FollowUpCasesPage />, { wrapper: MemoryRouter });
    await openCandidates(user);
    await user.click(
      screen.getByRole("button", {
        name: "테스트직원이 사후관리 대상으로 지정",
      }),
    );
    await user.type(screen.getByRole("textbox", { name: /지정 사유/ }), "사유");
    await user.click(screen.getByRole("button", { name: "지정하기" }));

    expect(
      await screen.findByText("이미 사후관리 대상으로 지정된 검진 건입니다."),
    ).toBeInTheDocument();
    expect(getFollowUpCandidates).toHaveBeenCalledTimes(1);

    await user.click(screen.getByRole("button", { name: "닫기" }));
    await waitFor(() => expect(getFollowUpCandidates).toHaveBeenCalledTimes(2));
  });

  it("UT-FE-HEALTH-050 지정 요청을 보내는 동안에는 지정하기 버튼을 막아 두 번 눌리지 않게 한다", async () => {
    let finish;
    vi.mocked(createFollowUpCase).mockReturnValue(
      new Promise((resolve) => {
        finish = resolve;
      }),
    );
    const user = userEvent.setup();

    render(<FollowUpCasesPage />, { wrapper: MemoryRouter });
    await openCandidates(user);
    await user.click(
      screen.getByRole("button", {
        name: "테스트직원이 사후관리 대상으로 지정",
      }),
    );
    await user.type(screen.getByRole("textbox", { name: /지정 사유/ }), "사유");
    await user.click(screen.getByRole("button", { name: "지정하기" }));

    expect(screen.getByRole("button", { name: "지정하기" })).toBeDisabled();
    await user.click(screen.getByRole("button", { name: "지정하기" }));
    expect(createFollowUpCase).toHaveBeenCalledTimes(1);

    finish({
      caseId: 902,
      status: "PENDING",
      designatedAt: "2026-12-17T05:20:00Z",
    });
    await waitFor(() =>
      expect(
        screen.getByText("테스트직원이님을 사후관리 대상으로 지정했어요."),
      ).toBeInTheDocument(),
    );
  });
});

describe("AI 초안 만들기 버튼", () => {
  const renderWithReviewRoute = () =>
    render(
      <MemoryRouter initialEntries={["/health/follow-up-cases"]}>
        <Routes>
          <Route
            path="/health/follow-up-cases"
            element={<FollowUpCasesPage />}
          />
          <Route
            path="/health/ai-reviews"
            element={<p>AI 분석 및 검토 화면 도착</p>}
          />
        </Routes>
      </MemoryRouter>,
    );

  const openDetail = async (user) => {
    await user.click(
      await screen.findByRole("button", { name: "테스트직원일" }),
    );
    return screen.findByRole("button", { name: "AI 초안 만들기" });
  };

  it("UT-FE-HEALTH-073 AI 초안 만들기를 누르면 해당 건으로 초안을 만들고, 기다리는 동안 버튼을 막으며, 성공하면 검토 화면으로 이동한다", async () => {
    vi.mocked(getFollowUpCase).mockResolvedValue(caseDetail());
    let finish;
    vi.mocked(createFollowUpDraft).mockReturnValue(
      new Promise((resolve) => {
        finish = resolve;
      }),
    );
    const user = userEvent.setup();

    renderWithReviewRoute();
    const button = await openDetail(user);
    await user.click(button);

    expect(createFollowUpDraft).toHaveBeenCalledWith(901);
    expect(
      screen.getByRole("button", { name: "AI 초안 만들기" }),
    ).toBeDisabled();
    expect(screen.getByText(/최대 1분/)).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "AI 초안 만들기" }));
    expect(createFollowUpDraft).toHaveBeenCalledTimes(1);

    finish({ draftId: 1001 });
    expect(
      await screen.findByText("AI 분석 및 검토 화면 도착"),
    ).toBeInTheDocument();
  });

  it("UT-FE-HEALTH-074 AI 서비스 오류(503)면 서버 문구를 보여 주고 이동하지 않으며 다시 누를 수 있다", async () => {
    vi.mocked(getFollowUpCase).mockResolvedValue(caseDetail());
    vi.mocked(createFollowUpDraft).mockRejectedValue(
      serverError(
        503,
        "SERVICE_UNAVAILABLE",
        "AI 서비스를 사용할 수 없습니다. 잠시 후 다시 시도해 주세요.",
      ),
    );
    const user = userEvent.setup();

    renderWithReviewRoute();
    await user.click(await openDetail(user));

    expect(
      await screen.findByText(
        "AI 서비스를 사용할 수 없습니다. 잠시 후 다시 시도해 주세요.",
      ),
    ).toBeInTheDocument();
    expect(screen.queryByText("AI 분석 및 검토 화면 도착")).toBeNull();
    expect(
      screen.getByRole("button", { name: "AI 초안 만들기" }),
    ).toBeEnabled();
  });

  it("UT-FE-HEALTH-076 완료·취소된 건에는 AI 초안 만들기 버튼이 없다", async () => {
    const user = userEvent.setup();

    for (const status of ["COMPLETED", "CANCELED"]) {
      vi.mocked(getFollowUpCase).mockResolvedValue(caseDetail({ status }));

      const { unmount } = renderWithReviewRoute();
      await user.click(
        await screen.findByRole("button", { name: "테스트직원일" }),
      );

      expect(await screen.findByText(/지정 사유/)).toBeInTheDocument();
      expect(
        screen.queryByRole("button", { name: "AI 초안 만들기" }),
      ).toBeNull();
      unmount();
    }
  });
});
