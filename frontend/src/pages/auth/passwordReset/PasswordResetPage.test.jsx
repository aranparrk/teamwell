import { act, fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  completePasswordReset,
  requestPasswordReset,
  resendPasswordResetCode,
} from "../../../api/authApi";
import { AuthContext } from "../../../auth/AuthContext";
import ThemeProvider from "../../../theme/ThemeProvider";
import LoginPage from "../LoginPage";
import PasswordResetPage from "./PasswordResetPage";

// 서버를 부르지 않고 재설정 API 결과를 직접 정한다.
vi.mock("../../../api/authApi", () => ({
  login: vi.fn(),
  requestPasswordReset: vi.fn(),
  resendPasswordResetCode: vi.fn(),
  completePasswordReset: vi.fn(),
}));

const EMAIL = "employee@teamwell.test";
const PASSWORD = "fake-password-only-for-test";
const SENT_MESSAGE = "가입된 계정이라면 등록된 휴대전화로 인증번호를 보냈어요.";

function secondsLater(seconds) {
  return new Date(Date.now() + seconds * 1000).toISOString();
}

function apiError(code, message) {
  return { response: { data: { error: { code, message } } } };
}

function renderFromLogin() {
  render(
    <ThemeProvider>
      <AuthContext.Provider
        value={{
          status: "anonymous",
          account: null,
          signIn() {},
          signOut() {},
        }}
      >
        <MemoryRouter initialEntries={["/login"]}>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route path="/password-reset" element={<PasswordResetPage />} />
          </Routes>
        </MemoryRouter>
      </AuthContext.Provider>
    </ThemeProvider>,
  );
}

function getButton(name) {
  return screen.getByRole("button", { name });
}

function getInput(label) {
  return screen.getByLabelText(label, { selector: "input" });
}

async function requestCode(user) {
  await user.click(screen.getByRole("link", { name: "비밀번호 재설정" }));
  await user.type(getInput(/이메일/), EMAIL);
  await user.click(getButton("인증번호 받기"));
  return screen.findByLabelText(/^인증번호/);
}

async function fillNewPassword(user, confirmation = PASSWORD) {
  await user.type(await requestCode(user), "012345");
  await user.type(getInput(/^새 비밀번호\*?$/), PASSWORD);
  await user.type(getInput(/새 비밀번호 확인/), confirmation);
  await user.click(getButton("비밀번호 변경"));
}

describe("비밀번호 재설정 화면", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(requestPasswordReset).mockImplementation(async () => ({
      resetToken: "fake-reset-token",
      expiresAt: secondsLater(300),
      resendAvailableAt: secondsLater(30),
      message: SENT_MESSAGE,
    }));
    vi.mocked(resendPasswordResetCode).mockImplementation(async () => ({
      resendAvailableAt: secondsLater(30),
      message: "인증번호를 다시 보냈어요.",
    }));
    vi.mocked(completePasswordReset).mockResolvedValue(undefined);
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it("UT-FE-AUTH-014 이메일, 인증번호와 새 비밀번호를 입력하면 로그인 화면으로 가서 변경을 알린다", async () => {
    const user = userEvent.setup();
    renderFromLogin();

    await fillNewPassword(user);

    expect(
      await screen.findByText("비밀번호가 변경되었습니다."),
    ).toBeInTheDocument();
    expect(screen.getByRole("heading", { name: "로그인" })).toBeInTheDocument();
    expect(requestPasswordReset).toHaveBeenCalledWith(EMAIL);
    expect(completePasswordReset).toHaveBeenCalledWith({
      resetToken: "fake-reset-token",
      smsCode: "012345",
      newPassword: PASSWORD,
      passwordConfirmation: PASSWORD,
    });
  });

  it("UT-FE-AUTH-015 인증번호를 요청하면 서버 안내 문구와 입력한 이메일을 보여 준다", async () => {
    const user = userEvent.setup();
    renderFromLogin();

    await requestCode(user);

    expect(screen.getByText(SENT_MESSAGE)).toBeInTheDocument();
    expect(screen.getByText(EMAIL)).toBeInTheDocument();
  });

  it("UT-FE-AUTH-016 인증번호가 틀리면 칸 아래에 알려 주고, 5번 틀리면 막고 처음부터 다시 하게 한다", async () => {
    vi.mocked(completePasswordReset)
      .mockRejectedValueOnce(
        apiError("VALIDATION_FAILED", "인증번호가 맞지 않거나 만료되었습니다."),
      )
      .mockRejectedValueOnce(
        apiError("RATE_LIMITED", "인증번호를 여러 번 틀렸습니다."),
      );
    const user = userEvent.setup();
    renderFromLogin();

    await fillNewPassword(user);
    expect(
      await screen.findByText("인증번호가 맞지 않거나 만료되었습니다."),
    ).toBeInTheDocument();
    expect(getInput(/^새 비밀번호\*?$/)).toHaveValue(PASSWORD);

    await user.click(getButton("비밀번호 변경"));
    expect(
      await screen.findByText("인증번호를 여러 번 틀렸습니다."),
    ).toBeInTheDocument();
    expect(getInput(/^인증번호/)).toBeDisabled();

    await user.click(getButton("처음부터 다시 하기"));
    expect(getInput(/이메일/)).toHaveValue(EMAIL);
  });

  it("UT-FE-AUTH-017 다시 받기는 30초 뒤에 열리고, 다시 받아도 5분 마감은 그대로다", async () => {
    vi.useFakeTimers();
    renderFromLogin();
    // 가짜 시계에서는 userEvent가 멈추므로 fireEvent로 누른다.
    const click = (element) => act(async () => fireEvent.click(element));
    await click(screen.getByRole("link", { name: "비밀번호 재설정" }));
    await click(getButton("인증번호 받기"));

    expect(getButton(/다시 받기 \(30초 뒤\)/)).toBeDisabled();
    await act(async () => vi.advanceTimersByTime(30_000));
    await click(getButton("인증번호 다시 받기"));
    expect(resendPasswordResetCode).toHaveBeenCalledWith("fake-reset-token");
    expect(screen.getByText("인증번호를 다시 보냈어요.")).toBeInTheDocument();
    expect(screen.getByText("남은 시간 4:30")).toBeInTheDocument();

    await act(async () => vi.advanceTimersByTime(270_000));
    expect(screen.getByText("인증 시간이 만료되었습니다.")).toBeInTheDocument();
    expect(getButton("처음부터 다시 하기")).toBeEnabled();
  });

  it("UT-FE-AUTH-018 새 비밀번호 확인이 다르면 알려 주고 서버에 보내지 않는다", async () => {
    const user = userEvent.setup();
    renderFromLogin();

    await fillNewPassword(user, `${PASSWORD}x`);

    expect(
      screen.getByText("비밀번호가 일치하지 않습니다."),
    ).toBeInTheDocument();
    expect(completePasswordReset).not.toHaveBeenCalled();
  });
});
