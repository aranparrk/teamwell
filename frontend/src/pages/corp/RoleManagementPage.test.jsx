import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { changeAccountRole } from "../../api/accountApi";
import { getEmployees } from "../../api/employeeApi";
import { AuthContext } from "../../auth/AuthContext";
import ThemeProvider from "../../theme/ThemeProvider";
import RoleManagementPage from "./RoleManagementPage";

vi.mock("../../api/accountApi", () => ({ changeAccountRole: vi.fn() }));
vi.mock("../../api/employeeApi", () => ({ getEmployees: vi.fn() }));

const EMPLOYEE = {
  employeeId: 22,
  employeeNo: "E0022",
  name: "홍길동",
  department: "인사팀",
  employmentStatus: "ACTIVE",
  registered: true,
  accountId: 12,
  role: "EMPLOYEE",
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
        <MemoryRouter initialEntries={["/corp/roles"]}>
          <RoleManagementPage />
        </MemoryRouter>
      </AuthContext.Provider>
    </ThemeProvider>,
  );
}

describe("CORP-05 임직원 권한 관리", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    getEmployees.mockResolvedValue({ items: [EMPLOYEE] });
    changeAccountRole.mockResolvedValue({
      accountId: 12,
      employeeId: 22,
      role: "HEALTH_MANAGER",
    });
  });

  it("UT-FE-CORP-012 직원 권한을 보건 담당자로 변경한다", async () => {
    const user = userEvent.setup();
    renderPage();

    const roleSelect = await screen.findByRole("combobox", {
      name: "홍길동 권한",
    });
    await user.selectOptions(roleSelect, "HEALTH_MANAGER");

    await waitFor(() =>
      expect(changeAccountRole).toHaveBeenCalledWith(12, "HEALTH_MANAGER"),
    );
    expect(await screen.findByText(/권한을 변경했습니다/)).toBeInTheDocument();
    expect(screen.getByText(/다시 로그인해야 합니다/)).toBeInTheDocument();
  });

  it("UT-FE-CORP-013 권한 변경 실패를 알리고 기존 역할을 유지한다", async () => {
    const user = userEvent.setup();
    changeAccountRole.mockRejectedValue({
      response: {
        data: {
          error: { message: "마지막 인사 담당자 권한은 변경할 수 없습니다." },
        },
      },
    });
    renderPage();

    const roleSelect = await screen.findByRole("combobox", {
      name: "홍길동 권한",
    });
    await user.selectOptions(roleSelect, "HEALTH_MANAGER");

    expect(
      await screen.findByText("마지막 인사 담당자 권한은 변경할 수 없습니다."),
    ).toBeInTheDocument();
    expect(roleSelect).toHaveValue("EMPLOYEE");
  });
});
