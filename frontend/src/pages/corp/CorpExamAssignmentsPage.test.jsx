import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  assignRegularExamTargets,
  getCorpExamAssignments,
  patchExamAssignmentDueDate,
} from "../../api/examAssignmentApi";
import { getEmployees } from "../../api/employeeApi";
import { AuthContext } from "../../auth/AuthContext";
import ThemeProvider from "../../theme/ThemeProvider";
import CorpExamAssignmentsPage from "./CorpExamAssignmentsPage";

vi.mock("../../api/examAssignmentApi", () => ({
  assignRegularExamTargets: vi.fn(),
  getCorpExamAssignments: vi.fn(),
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
});
