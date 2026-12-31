import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  createEmployee,
  getEmployee,
  getEmployees,
  patchEmployee,
  resignEmployee,
} from "../../api/employeeApi";
import { AuthContext } from "../../auth/AuthContext";
import ThemeProvider from "../../theme/ThemeProvider";
import EmployeeManagementPage from "./EmployeeManagementPage";

vi.mock("../../api/employeeApi", () => ({
  createEmployee: vi.fn(),
  getEmployee: vi.fn(),
  getEmployees: vi.fn(),
  patchEmployee: vi.fn(),
  resignEmployee: vi.fn(),
}));

const EMPLOYEE = {
  employeeId: 12,
  employeeNo: "E0012",
  name: "홍길동",
  phoneNumber: "010-1234-5678",
  workEmail: "employee@teamwell.test",
  birthDate: "1990-01-15",
  gender: "FEMALE",
  department: "인사팀",
  jobTitle: "대리",
  joinedOn: "2020-03-02",
  employmentStatus: "ACTIVE",
  attendanceStatus: "NOT_EXAMINED",
  registered: true,
  accountId: 34,
  role: "EMPLOYEE",
};

function renderAt(path) {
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
        <MemoryRouter initialEntries={[path]}>
          <Routes>
            <Route
              path="/corp/employees"
              element={<EmployeeManagementPage />}
            />
            <Route
              path="/corp/employees/:employeeId"
              element={<EmployeeManagementPage />}
            />
          </Routes>
        </MemoryRouter>
      </AuthContext.Provider>
    </ThemeProvider>,
  );
}

describe("CORP-01 임직원 화면", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    getEmployees.mockResolvedValue({ items: [EMPLOYEE], page: 0, size: 10, totalCount: 1, totalPages: 1 });
    getEmployee.mockResolvedValue(EMPLOYEE);
    createEmployee.mockResolvedValue({ ...EMPLOYEE, employeeId: 13 });
    patchEmployee.mockResolvedValue({ ...EMPLOYEE, name: "김길동" });
    resignEmployee.mockResolvedValue({ employeeId: 12, endedAt: "2026-12-29T00:00:00" });
  });

  it("UT-FE-CORP-004 목록과 가입 상태를 표시한다", async () => {
    const user = userEvent.setup();
    getEmployees.mockImplementation(({ page }) => Promise.resolve({
      items: [EMPLOYEE], page, size: 10, totalCount: 15, totalPages: 2,
    }));
    renderAt("/corp/employees");

    expect(await screen.findByText("홍길동")).toBeInTheDocument();
    expect(screen.getByText("가입 완료")).toBeInTheDocument();
    expect(screen.getByText("인사팀")).toBeInTheDocument();
    expect(screen.getAllByText("미수검")).toHaveLength(2);
    expect(getEmployees).toHaveBeenCalledWith({
      keyword: "", employmentStatus: "", attendanceStatus: "", page: 0, size: 10,
    });
    await user.click(screen.getByRole("button", { name: "2페이지" }));
    await waitFor(() => expect(getEmployees).toHaveBeenLastCalledWith({
      keyword: "", employmentStatus: "", attendanceStatus: "", page: 1, size: 10,
    }));
    await user.selectOptions(screen.getByLabelText("재직 상태 필터"), "ACTIVE");
    await waitFor(() => expect(getEmployees).toHaveBeenLastCalledWith({
      keyword: "", employmentStatus: "ACTIVE", attendanceStatus: "", page: 0, size: 10,
    }));
  });

  it("UT-FE-CORP-005 상세 화면에서 수정하면 변경한 필드만 PATCH한다", async () => {
    const user = userEvent.setup();
    renderAt("/corp/employees/12");

    await screen.findByRole("heading", { name: "홍길동" });
    expect(screen.getByText("미수검")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "정보 수정" }));
    const nameInput = screen.getByLabelText(/이름/);
    await user.clear(nameInput);
    await user.type(nameInput, "김길동");
    await user.click(screen.getByRole("button", { name: "변경 저장" }));

    await waitFor(() =>
      expect(patchEmployee).toHaveBeenCalledWith(12, { name: "김길동" }),
    );
    await waitFor(() => expect(getEmployee).toHaveBeenCalledTimes(2));
    expect(createEmployee).not.toHaveBeenCalled();
  });

  it("UT-FE-CORP-006 등록 폼에서 입력한 임직원 정보를 제출한다", async () => {
    renderAt("/corp/employees");
    const user = userEvent.setup();

    await screen.findByRole("button", { name: "홍길동 상세 보기" });
    await user.click(screen.getByRole("button", { name: "임직원 등록" }));
    await user.type(screen.getByPlaceholderText("E0001"), "E0013");
    await user.type(screen.getByPlaceholderText("홍길동"), "김길동");
    await user.type(screen.getByLabelText(/생년월일/), "1992-02-03");
    await user.selectOptions(screen.getByLabelText(/성별/), "MALE");
    await user.type(screen.getByLabelText(/사내메일/), "new@teamwell.test");
    await user.type(screen.getByLabelText(/부서/), "운영팀");
    await user.type(screen.getByLabelText(/직급/), "사원");
    await user.type(screen.getByLabelText(/입사일/), "2026-01-02");
    await user.type(screen.getByLabelText(/전화번호/), "010-8765-4321");
    await user.click(screen.getByRole("button", { name: "등록", exact: true }));

    await waitFor(() =>
      expect(createEmployee).toHaveBeenCalledWith({
        employeeNo: "E0013",
        name: "김길동",
        birthDate: "1992-02-03",
        gender: "MALE",
        workEmail: "new@teamwell.test",
        department: "운영팀",
        jobTitle: "사원",
        joinedOn: "2026-01-02",
        phoneNumber: "010-8765-4321",
      }),
    );
  });

  it("UT-FE-CORP-018 퇴사일을 확인받고 퇴사 처리를 요청한다", async () => {
    const user = userEvent.setup();
    const confirmSpy = vi.spyOn(window, "confirm").mockReturnValue(true);
    renderAt("/corp/employees/12");

    await screen.findByRole("heading", { name: "홍길동" });
    await user.clear(screen.getByLabelText(/퇴사일/));
    await user.type(screen.getByLabelText(/퇴사일/), "2026-12-28");
    await user.click(screen.getByRole("button", { name: "퇴사 처리" }));

    expect(confirmSpy).toHaveBeenCalledWith(
      expect.stringContaining("홍길동님의 2026-12-28 퇴사를 처리할까요?"),
    );
    await waitFor(() => expect(resignEmployee).toHaveBeenCalledWith("12", "2026-12-28"));
    await waitFor(() => expect(getEmployee).toHaveBeenCalledTimes(2));
    confirmSpy.mockRestore();
  });

  it("UT-FE-CORP-019 퇴사 처리 확인을 취소하면 API를 호출하지 않는다", async () => {
    const user = userEvent.setup();
    const confirmSpy = vi.spyOn(window, "confirm").mockReturnValue(false);
    renderAt("/corp/employees/12");

    await screen.findByRole("heading", { name: "홍길동" });
    await user.click(screen.getByRole("button", { name: "퇴사 처리" }));

    expect(confirmSpy).toHaveBeenCalledOnce();
    expect(resignEmployee).not.toHaveBeenCalled();
    confirmSpy.mockRestore();
  });
});
