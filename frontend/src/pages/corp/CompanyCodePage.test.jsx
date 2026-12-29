import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getMyCompany } from "../../api/companyApi";
import { AuthContext } from "../../auth/AuthContext";
import ThemeProvider from "../../theme/ThemeProvider";
import CompanyCodePage from "./CompanyCodePage";

vi.mock("../../api/companyApi", () => ({ getMyCompany: vi.fn() }));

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
        <MemoryRouter initialEntries={["/corp/company-code"]}>
          <CompanyCodePage />
        </MemoryRouter>
      </AuthContext.Provider>
    </ThemeProvider>,
  );
}

describe("CORP-06 기업 코드 화면", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    getMyCompany.mockResolvedValue({
      companyId: 40,
      companyCode: "TW-12AB-34CD",
      companyName: "TeamWell 테스트 기업",
    });
  });

  it("UT-FE-CORP-007 회사 이름과 직원 가입용 기업 코드를 표시한다", async () => {
    renderPage();

    expect(
      await screen.findByRole("heading", { name: "TeamWell 테스트 기업" }),
    ).toBeInTheDocument();
    expect(screen.getByLabelText("기업 코드")).toHaveTextContent(
      "TW-12AB-34CD",
    );
    expect(getMyCompany).toHaveBeenCalledTimes(1);
  });

  it("UT-FE-CORP-008 기업 코드가 아직 없으면 미발급 안내를 표시한다", async () => {
    getMyCompany.mockResolvedValue({
      companyId: 40,
      companyCode: null,
      companyName: "TeamWell 테스트 기업",
    });
    renderPage();

    expect(
      await screen.findByText("아직 발급된 기업 코드가 없습니다."),
    ).toBeInTheDocument();
  });
});
