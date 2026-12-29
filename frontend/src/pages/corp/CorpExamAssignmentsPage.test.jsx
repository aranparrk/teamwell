import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  assignRegularExamTargets,
  getCorpExamAssignments,
  patchExamAssignmentDueDate,
} from "../../api/examAssignmentApi";
import { AuthContext } from "../../auth/AuthContext";
import ThemeProvider from "../../theme/ThemeProvider";
import CorpExamAssignmentsPage from "./CorpExamAssignmentsPage";

vi.mock("../../api/examAssignmentApi", () => ({
  assignRegularExamTargets: vi.fn(),
  getCorpExamAssignments: vi.fn(),
  patchExamAssignmentDueDate: vi.fn(),
}));

const ITEM = {
  assignmentId: 71,
  employeeId: 1,
  employeeNo: "E0001",
  name: "홍길동",
  department: "인사팀",
  jobTitle: "대리",
  attendanceStatus: "NOT_EXAMINED",
  pdfSubmitted: false,
  reviewStatus: null,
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
    assignRegularExamTargets.mockResolvedValue({
      examYear: 2026,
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
    await user.click(screen.getByRole("button", { name: "올해 대상 지정" }));

    await waitFor(() =>
      expect(assignRegularExamTargets).toHaveBeenCalledTimes(1),
    );
    expect(
      await screen.findByText(/정기검진 대상 1명을 추가했습니다/),
    ).toBeInTheDocument();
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
        department: "",
        jobTitle: "",
        attendanceStatus: "COMPLETED",
        reviewStatus: "",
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
