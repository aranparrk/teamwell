import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  assignRegularExamTargets,
  confirmExamAttendance,
  getCorpExamAssignments,
  patchCorpExamAssignmentDueDates,
  patchExamAssignmentDueDate,
} from "../../api/examAssignmentApi";
import { getEmployees } from "../../api/employeeApi";
import { AuthContext } from "../../auth/AuthContext";
import ThemeProvider from "../../theme/ThemeProvider";
import CorpExamAssignmentsPage from "./CorpExamAssignmentsPage";

vi.mock("../../api/examAssignmentApi", () => ({
  assignRegularExamTargets: vi.fn(),
  confirmExamAttendance: vi.fn(),
  downloadCorpExamAssignments: vi.fn(),
  getCorpExamAssignments: vi.fn(),
  patchCorpExamAssignmentDueDates: vi.fn(),
  patchExamAssignmentDueDate: vi.fn(),
}));
vi.mock("../../api/employeeApi", () => ({ getEmployees: vi.fn() }));

const CURRENT_YEAR = new Date().getFullYear();
const ITEM = {
  assignmentId: 71,
  employeeId: 1,
  employeeNo: "E0001",
  employeeName: "홍길동",
  department: "인사팀",
  jobTitle: "대리",
  attendanceStatus: "NOT_EXAMINED",
  reportedExamOn: "2026-12-20",
  completedAt: null,
  examYear: CURRENT_YEAR,
  pdfSubmitted: false,
  reviewStatus: "NOT_SUBMITTED",
  dueOn: null,
};
function renderPage() {
  return render(
    <ThemeProvider>
      <AuthContext.Provider
        value={{
          status: "authenticated",
          account: { accountId: 1, role: "COMPANY_ADMIN" },
          signIn() {},
          signOut: async () => {},
        }}
      >
        <MemoryRouter initialEntries={["/corp/exams"]}>
          <CorpExamAssignmentsPage />
        </MemoryRouter>
      </AuthContext.Provider>
    </ThemeProvider>,
  );
}

describe("CORP-07 검진 대상 관리", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    HTMLDialogElement.prototype.showModal = function showModal() {
      this.setAttribute("open", "");
    };
    HTMLDialogElement.prototype.close = function close() {
      this.removeAttribute("open");
    };
    getCorpExamAssignments.mockResolvedValue({
      items: [ITEM],
      page: 0,
      size: 20,
      totalCount: 1,
      totalPages: 1,
    });
    getEmployees.mockResolvedValue({
      items: [{ employeeId: 1, employeeNo: "E0001", name: "홍길동" }],
      page: 0,
      size: 100,
      totalCount: 1,
      totalPages: 1,
    });
    assignRegularExamTargets.mockResolvedValue({
      examYear: CURRENT_YEAR,
      createdCount: 1,
      skippedCount: 2,
    });
    patchExamAssignmentDueDate.mockResolvedValue({
      ...ITEM,
      dueOn: "2027-12-31",
    });
    confirmExamAttendance.mockResolvedValue({
      ...ITEM,
      attendanceStatus: "EXCLUDED",
    });
    patchCorpExamAssignmentDueDates.mockResolvedValue(undefined);
  });

  it("UT-FE-CORP-009 정기검진 대상을 지정하고 처리 결과를 보여준다", async () => {
    const user = userEvent.setup();
    renderPage();
    await screen.findByText("홍길동");
    await user.click(await screen.findByLabelText("홍길동 (E0001)"));
    await user.type(screen.getByLabelText("공통 마감일"), "2027-12-31");
    await user.click(screen.getByRole("button", { name: "선택 대상 지정" }));

    await waitFor(() =>
      expect(assignRegularExamTargets).toHaveBeenCalledWith({
        examYear: CURRENT_YEAR,
        dueOn: "2027-12-31",
        employeeIds: [1],
      }),
    );
    expect(
      await screen.findByText(/정기검진 대상 1명을 추가했습니다/),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("table", { name: "정기검진 대상 목록" }),
    ).toHaveTextContent("미제출");
  });

  it("UT-FE-CORP-010 검진 상태 필터를 바꾸면 첫 페이지에서 다시 조회한다", async () => {
    const user = userEvent.setup();
    renderPage();
    await screen.findByText("홍길동");
    await user.selectOptions(
      screen.getByLabelText("수검 상태 필터"),
      "COMPLETED",
    );

    await waitFor(() =>
      expect(getCorpExamAssignments).toHaveBeenLastCalledWith({
        keyword: "",
        department: "",
        jobTitle: "",
        attendanceStatus: "COMPLETED",
        reviewStatus: "",
        examYear: CURRENT_YEAR,
        page: 0,
        size: 20,
      }),
    );
  });

  it("UT-FE-CORP-011 직원별 마감일을 저장한다", async () => {
    const user = userEvent.setup();
    renderPage();
    const dateInput = await screen.findByLabelText("홍길동 마감일");
    await user.type(dateInput, "2027-12-31");
    await user.click(screen.getByRole("button", { name: "저장" }));

    await waitFor(() =>
      expect(patchExamAssignmentDueDate).toHaveBeenCalledWith(71, "2027-12-31"),
    );
    expect(
      await screen.findByText("검진 마감일을 저장했습니다."),
    ).toBeInTheDocument();
  });

  it("UT-FE-CORP-015 신고 검진일을 확인하고 정기검진 수검 상태를 확정한다", async () => {
    const user = userEvent.setup();
    renderPage();

    expect(await screen.findByText("2026-12-20")).toBeInTheDocument();
    const status = screen.getByRole("combobox", { name: "홍길동 수검 상태" });
    expect(
      status.querySelector('option[value="PENDING_CONFIRMATION"]'),
    ).toBeNull();
    await user.selectOptions(status, "EXCLUDED");

    await waitFor(() =>
      expect(confirmExamAttendance).toHaveBeenCalledWith(71, "EXCLUDED"),
    );
    expect(
      await screen.findByText("수검 상태를 확정했습니다."),
    ).toBeInTheDocument();
  });

  it("UT-FE-CORP-016 수검 상태 확정이 실패하면 서버 안내를 보여 주고 기존 상태를 유지한다", async () => {
    const user = userEvent.setup();
    confirmExamAttendance.mockRejectedValue({
      response: {
        data: { error: { message: "정기검진 대상만 확정할 수 있습니다." } },
      },
    });
    renderPage();

    const status = await screen.findByRole("combobox", {
      name: "홍길동 수검 상태",
    });
    await user.selectOptions(status, "EXCLUDED");

    expect(
      await screen.findByText("정기검진 대상만 확정할 수 있습니다."),
    ).toBeInTheDocument();
    expect(status).toHaveValue("NOT_EXAMINED");
  });

  it("UT-FE-CORP-017 확인 대기 상태를 비활성 옵션으로 현재 값에 표시한다", async () => {
    getCorpExamAssignments.mockResolvedValue({
      items: [{ ...ITEM, attendanceStatus: "PENDING_CONFIRMATION" }],
      page: 0,
      size: 20,
      totalCount: 1,
      totalPages: 1,
    });
    renderPage();

    const status = await screen.findByRole("combobox", {
      name: "홍길동 수검 상태",
    });
    const pendingOption = status.querySelector(
      'option[value="PENDING_CONFIRMATION"]',
    );
    expect(status).toHaveValue("PENDING_CONFIRMATION");
    expect(pendingOption).toHaveTextContent("확인 대기");
    expect(pendingOption).toBeDisabled();
  });

  it("UT-FE-CORP-040 1440px 화면에서 수검 상태 선택 칸에 한글이 보일 너비를 둔다", async () => {
    window.innerWidth = 1440;
    renderPage();

    const status = await screen.findByRole("combobox", {
      name: "홍길동 수검 상태",
    });
    expect(status.style.minWidth).toBe("7rem");
    expect(status).toHaveDisplayValue("미수검");
    expect(
      screen.getByRole("columnheader", { name: "제외" }),
    ).toBeInTheDocument();
  });

  it("UT-FE-CORP-042 확정 시각은 서울 날짜만 표시한다", async () => {
    getCorpExamAssignments.mockResolvedValue({
      items: [
        {
          ...ITEM,
          attendanceStatus: "COMPLETED",
          completedAt: "2027-12-30T15:30:00Z",
        },
      ],
      page: 0,
      size: 20,
      totalCount: 1,
      totalPages: 1,
    });
    renderPage();

    expect(await screen.findByText("2027. 12. 31.")).toBeInTheDocument();
  });

  it("UT-FE-CORP-039 제외 대상을 확인한 뒤 공통 마감일을 일괄 변경한다", async () => {
    const user = userEvent.setup();
    renderPage();
    await screen.findByText("홍길동");
    await user.type(screen.getByLabelText("공통 마감일"), "2027-12-31");
    await user.click(screen.getByLabelText("홍길동 일괄 마감일 변경에서 제외"));
    await user.click(
      screen.getByRole("button", { name: "공통 마감일 일괄 변경" }),
    );

    expect(screen.getByRole("dialog")).toHaveTextContent(
      "제외한 1명은 그대로 둡니다",
    );
    expect(screen.getByRole("dialog")).toHaveTextContent(
      "현재 목록 필터와 관계없이",
    );
    await user.click(screen.getByRole("button", { name: "변경" }));

    await waitFor(() =>
      expect(patchCorpExamAssignmentDueDates).toHaveBeenCalledWith({
        examYear: CURRENT_YEAR,
        dueOn: "2027-12-31",
        excludeAssignmentIds: [71],
      }),
    );
    expect(
      await screen.findByText(/공통 마감일을 변경했습니다/),
    ).toBeInTheDocument();
  });

  it("UT-FE-CORP-041 일괄 마감일 변경이 실패하면 확인 창을 닫고 오류를 보여준다", async () => {
    const user = userEvent.setup();
    patchCorpExamAssignmentDueDates.mockRejectedValue({
      response: { data: { error: { message: "마감일 변경에 실패했습니다." } } },
    });
    renderPage();
    await screen.findByText("홍길동");
    await user.type(screen.getByLabelText("공통 마감일"), "2027-12-31");
    await user.click(
      screen.getByRole("button", { name: "공통 마감일 일괄 변경" }),
    );
    await user.click(screen.getByRole("button", { name: "변경" }));

    expect(
      await screen.findByText("마감일 변경에 실패했습니다."),
    ).toBeInTheDocument();
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  });
});
