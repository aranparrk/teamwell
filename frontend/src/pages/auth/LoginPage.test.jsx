import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { login } from "../../api/authApi";
import { AuthContext } from "../../auth/AuthContext";
import { ROLES } from "../../auth/roles";
import ThemeProvider from "../../theme/ThemeProvider";
import LoginPage from "./LoginPage";

// 서버를 부르지 않고 로그인 API 결과를 직접 정한다.
vi.mock("../../api/authApi", () => ({ login: vi.fn() }));

function renderLoginPage(signIn = vi.fn()) {
  // AuthLayout의 로고가 테마(라이트·다크)를 읽으므로 ThemeProvider로 감싼다.
  render(
    <ThemeProvider>
      <AuthContext.Provider
        value={{ status: "anonymous", account: null, signIn, signOut() {} }}
      >
        <MemoryRouter initialEntries={["/login"]}>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route path="/corp" element={<p>인사 관리 화면</p>} />
          </Routes>
        </MemoryRouter>
      </AuthContext.Provider>
    </ThemeProvider>,
  );
  return { signIn };
}

// "비밀번호 표시" 버튼도 이름에 비밀번호가 들어가므로 입력 칸만 고른다.
function getPasswordInput() {
  return screen.getByLabelText(/비밀번호/, { selector: "input" });
}

async function submit(email, password) {
  const user = userEvent.setup();
  await user.type(screen.getByLabelText(/이메일/), email);
  await user.type(getPasswordInput(), password);
  await user.click(screen.getByRole("button", { name: "로그인" }));
}

describe("로그인 화면", () => {
  beforeEach(() => {
    vi.mocked(login).mockReset();
  });

  it("UT-FE-AUTH-001 로그인에 성공하면 로그인 상태로 바꾸고 역할의 첫 화면으로 간다", async () => {
    const loginData = {
      accessToken: "fake-access-token",
      tokenType: "Bearer",
      accountId: 2,
      role: ROLES.COMPANY_ADMIN,
      companyId: 1,
      employeeId: 1,
    };
    vi.mocked(login).mockResolvedValue(loginData);
    const { signIn } = renderLoginPage();

    await submit("hr@teamwell.test", "fake-password");

    expect(login).toHaveBeenCalledWith({
      email: "hr@teamwell.test",
      password: "fake-password",
    });
    expect(signIn).toHaveBeenCalledWith(loginData);
    expect(await screen.findByText("인사 관리 화면")).toBeInTheDocument();
  });

  it("UT-FE-AUTH-002 이메일·비밀번호가 틀리면 서버 문구를 보여 주고 비밀번호만 비운 뒤 비밀번호 칸으로 옮긴다", async () => {
    vi.mocked(login).mockRejectedValue({
      response: {
        status: 401,
        data: {
          error: {
            code: "INVALID_CREDENTIALS",
            message: "이메일 또는 비밀번호를 확인해 주세요.",
          },
        },
      },
    });
    const { signIn } = renderLoginPage();

    await submit("hr@teamwell.test", "fake-wrong-password");

    expect(
      await screen.findByText("이메일 또는 비밀번호를 확인해 주세요."),
    ).toBeInTheDocument();
    const passwordInput = getPasswordInput();
    expect(passwordInput).toHaveValue("");
    expect(passwordInput).toHaveFocus();
    expect(screen.getByLabelText(/이메일/)).toHaveValue("hr@teamwell.test");
    expect(signIn).not.toHaveBeenCalled();
  });
});
