import { act, fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  confirmSmsVerification,
  getTerms,
  reaffiliate,
  register,
  sendSmsVerification,
  verifyAffiliation,
  verifyReaffiliationIdentity,
} from "../../../api/authApi";
import { AuthContext } from "../../../auth/AuthContext";
import ThemeProvider from "../../../theme/ThemeProvider";
import LoginPage from "../LoginPage";
import SignupPage from "./SignupPage";

// 서버를 부르지 않고 가입 API 결과를 직접 정한다.
vi.mock("../../../api/authApi", () => ({
  login: vi.fn(),
  verifyAffiliation: vi.fn(),
  sendSmsVerification: vi.fn(),
  confirmSmsVerification: vi.fn(),
  getTerms: vi.fn(),
  register: vi.fn(),
  verifyReaffiliationIdentity: vi.fn(),
  reaffiliate: vi.fn(),
}));

const PASSWORD = "fake-password-only-for-test";
const TERMS = [
  {
    termCode: "SERVICE_TERMS",
    termVersion: "v0.2",
    title: "서비스 이용약관",
    content: "가짜 이용약관 본문",
    required: true,
  },
  {
    termCode: "PRIVACY_COLLECTION",
    termVersion: "v0.2",
    title: "개인정보 수집·이용 동의",
    content: "가짜 개인정보 본문",
    required: true,
  },
];

function secondsLater(seconds) {
  return new Date(Date.now() + seconds * 1000).toISOString();
}

function apiError(code, message) {
  return { response: { data: { error: { code, message } } } };
}

function renderSignupPage() {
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
        <MemoryRouter initialEntries={["/signup"]}>
          <Routes>
            <Route path="/signup" element={<SignupPage />} />
            <Route path="/login" element={<LoginPage />} />
          </Routes>
        </MemoryRouter>
      </AuthContext.Provider>
    </ThemeProvider>,
  );
}

async function passAffiliation(user) {
  await user.type(screen.getByLabelText(/기업코드/), "TW-0000-TEST");
  await user.type(screen.getByLabelText(/사번/), "TEST-9999");
  await user.click(screen.getByRole("button", { name: "소속 확인" }));
}

async function receiveCode(user) {
  await passAffiliation(user);
  await user.click(
    await screen.findByRole("button", { name: "인증번호 받기" }),
  );
  return screen.findByLabelText(/인증번호/);
}

async function passPhone(user) {
  await user.type(await receiveCode(user), "012345");
  await user.click(screen.getByRole("button", { name: "인증번호 확인" }));
  return screen.findByLabelText(/이메일/);
}

async function fillAccount(user) {
  await user.type(await passPhone(user), "new@teamwell.test");
  await user.type(
    screen.getByLabelText(/^비밀번호\*?$/, { selector: "input" }),
    PASSWORD,
  );
  await user.type(
    screen.getByLabelText(/비밀번호 확인/, { selector: "input" }),
    PASSWORD,
  );
}

describe("회원가입 화면", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(verifyAffiliation).mockResolvedValue({
      affiliationToken: "fake-affiliation-token",
      phoneLast4: "9999",
      expiresAt: secondsLater(600),
    });
    vi.mocked(sendSmsVerification).mockImplementation(async () => ({
      verificationToken: "fake-verification-token",
      expiresAt: secondsLater(300),
      resendAvailableAt: secondsLater(30),
      remainingAttempts: 5,
    }));
    vi.mocked(confirmSmsVerification).mockResolvedValue({
      signupToken: "fake-signup-token",
      registrationType: "EMPLOYEE",
      expiresAt: secondsLater(1800),
    });
    vi.mocked(getTerms).mockResolvedValue(TERMS);
    vi.mocked(register).mockResolvedValue({ accountId: 1 });
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it("UT-FE-AUTH-007 소속 확인, 인증번호, 약관 동의를 거쳐 가입하면 로그인 화면으로 가서 완료를 알린다", async () => {
    const user = userEvent.setup();
    renderSignupPage();

    await fillAccount(user);
    expect(screen.getByRole("button", { name: "가입하기" })).toBeDisabled();
    await user.click(screen.getByLabelText("모두 동의합니다"));
    await user.click(screen.getByRole("button", { name: "가입하기" }));

    expect(
      await screen.findByText("가입이 완료되었습니다."),
    ).toBeInTheDocument();
    expect(screen.getByRole("heading", { name: "로그인" })).toBeInTheDocument();
    expect(confirmSmsVerification).toHaveBeenCalledWith({
      affiliationToken: "fake-affiliation-token",
      verificationToken: "fake-verification-token",
      code: "012345",
    });
    expect(register).toHaveBeenCalledWith({
      signupToken: "fake-signup-token",
      email: "new@teamwell.test",
      password: PASSWORD,
      passwordConfirmation: PASSWORD,
      consents: [
        { termCode: "SERVICE_TERMS", termVersion: "v0.2" },
        { termCode: "PRIVACY_COLLECTION", termVersion: "v0.2" },
      ],
    });
  });

  it("UT-FE-AUTH-008 기업코드·사번이 틀리면 입력값을 두고 서버 문구를 보여 준다", async () => {
    vi.mocked(verifyAffiliation).mockRejectedValue(
      apiError("RESOURCE_NOT_FOUND", "기업코드 또는 사번을 확인해 주세요."),
    );
    const user = userEvent.setup();
    renderSignupPage();

    await passAffiliation(user);

    expect(
      await screen.findByText("기업코드 또는 사번을 확인해 주세요."),
    ).toBeInTheDocument();
    expect(screen.getByLabelText(/기업코드/)).toHaveValue("TW-0000-TEST");
    expect(screen.getByLabelText(/사번/)).toHaveValue("TEST-9999");
  });

  it("UT-FE-AUTH-009 인증번호가 틀리면 칸 아래에 알려 주고, 5번 틀리면 입력과 재발송을 막는다", async () => {
    const user = userEvent.setup();
    renderSignupPage();
    vi.mocked(confirmSmsVerification).mockRejectedValueOnce(
      apiError("VALIDATION_FAILED", "인증번호가 일치하지 않습니다."),
    );
    vi.mocked(confirmSmsVerification).mockRejectedValueOnce(
      apiError("RATE_LIMITED", "인증번호를 여러 번 틀렸습니다."),
    );

    const codeInput = await receiveCode(user);
    await user.type(codeInput, "999999");
    await user.click(screen.getByRole("button", { name: "인증번호 확인" }));
    expect(
      await screen.findByText("인증번호가 일치하지 않습니다."),
    ).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "인증번호 확인" }));
    expect(
      await screen.findByText(/인증번호를 여러 번 틀렸습니다/),
    ).toBeInTheDocument();
    expect(codeInput).toBeDisabled();
    expect(
      screen.getByRole("button", { name: "인증번호 다시 받기" }),
    ).toBeDisabled();
  });

  it("UT-FE-AUTH-010 재발송은 30초 뒤에 열리고, 5분이 지나면 만료를 알리고 입력을 막는다", async () => {
    vi.useFakeTimers();
    renderSignupPage();
    // 가짜 시계에서는 userEvent가 멈추므로 fireEvent로 누른다.
    const click = (name) =>
      act(async () => fireEvent.click(screen.getByRole("button", { name })));
    await click("소속 확인");
    await click("인증번호 받기");

    expect(
      screen.getByRole("button", { name: /다시 받기 \(30초 뒤\)/ }),
    ).toBeDisabled();
    await act(async () => vi.advanceTimersByTime(30_000));
    expect(
      screen.getByRole("button", { name: "인증번호 다시 받기" }),
    ).toBeEnabled();

    await act(async () => vi.advanceTimersByTime(270_000));
    expect(screen.getByText("인증 시간이 만료되었습니다.")).toBeInTheDocument();
    expect(screen.getByLabelText(/인증번호/)).toBeDisabled();
    expect(
      screen.getByRole("button", { name: "인증번호 다시 받기" }),
    ).toBeEnabled();
  });

  it("UT-FE-AUTH-011 소속 확인이 만료되면 첫 단계로 돌아가 이유를 알려 준다", async () => {
    vi.mocked(sendSmsVerification).mockRejectedValue(
      apiError("AUTH_REQUIRED", "소속 확인이 만료되었습니다."),
    );
    const user = userEvent.setup();
    renderSignupPage();

    await passAffiliation(user);
    await user.click(
      await screen.findByRole("button", { name: "인증번호 받기" }),
    );

    expect(
      await screen.findByText("소속 확인이 만료되었습니다."),
    ).toBeInTheDocument();
    expect(screen.getByLabelText(/기업코드/)).toBeInTheDocument();
  });

  it("UT-FE-AUTH-012 이미 쓰는 이메일이면 이메일 칸 아래에 알려 주고 입력값을 유지한다", async () => {
    vi.mocked(register).mockRejectedValue(
      apiError("DUPLICATE_RESOURCE", "이미 사용 중인 이메일입니다."),
    );
    const user = userEvent.setup();
    renderSignupPage();

    await fillAccount(user);
    await user.click(screen.getByLabelText("모두 동의합니다"));
    await user.click(screen.getByRole("button", { name: "가입하기" }));

    expect(
      await screen.findByText("이미 사용 중인 이메일입니다."),
    ).toBeInTheDocument();
    expect(screen.getByLabelText(/이메일/)).toHaveValue("new@teamwell.test");
    expect(screen.getByLabelText("모두 동의합니다")).toBeChecked();
  });

  it("UT-FE-AUTH-013 비밀번호 확인이 다르면 칸을 벗어날 때 알려 주고, 같아지면 지운다", async () => {
    const user = userEvent.setup();
    renderSignupPage();
    await fillAccount(user);
    const confirmation = screen.getByLabelText(/비밀번호 확인/, {
      selector: "input",
    });

    await user.type(confirmation, "x");
    expect(
      screen.queryByText("비밀번호가 일치하지 않습니다."),
    ).not.toBeInTheDocument();
    await user.tab();
    expect(
      screen.getByText("비밀번호가 일치하지 않습니다."),
    ).toBeInTheDocument();

    await user.type(confirmation, "{Backspace}");
    expect(
      screen.queryByText("비밀번호가 일치하지 않습니다."),
    ).not.toBeInTheDocument();
  });

  async function connectExistingAccount(user) {
    await passPhone(user);
    await user.click(
      screen.getByRole("button", { name: "이전 회사에서 쓰던 계정 연결하기" }),
    );
    await user.type(
      screen.getByLabelText(/쓰던 계정의 이메일/),
      "former@teamwell.test",
    );
    await user.type(
      screen.getByLabelText(/^비밀번호\*?$/, { selector: "input" }),
      PASSWORD,
    );
    await user.click(
      screen.getByRole("button", { name: "본인 확인하고 연결하기" }),
    );
  }

  it("UT-FE-AUTH-050 쓰던 계정을 연결하면 새로 가입하지 않고 로그인 화면으로 가서 완료를 알린다", async () => {
    vi.mocked(verifyReaffiliationIdentity).mockResolvedValue({
      accountProofToken: "fake-account-proof",
    });
    vi.mocked(reaffiliate).mockResolvedValue({ accountId: 1, login: null });
    const user = userEvent.setup();
    renderSignupPage();

    await connectExistingAccount(user);

    expect(
      await screen.findByText(/쓰던 계정이 새 회사에 연결되었습니다/),
    ).toBeInTheDocument();
    expect(verifyReaffiliationIdentity).toHaveBeenCalledWith({
      email: "former@teamwell.test",
      password: PASSWORD,
    });
    expect(reaffiliate).toHaveBeenCalledWith({
      signupToken: "fake-signup-token",
      accountProofToken: "fake-account-proof",
      profile: undefined,
    });
    expect(register).not.toHaveBeenCalled();
  });

  it("UT-FE-AUTH-051 비밀번호가 틀리면 비밀번호만 비우고, 이전 소속이 남아 있으면 이유를 보여 주며 연결하지 않는다", async () => {
    vi.mocked(verifyReaffiliationIdentity)
      .mockRejectedValueOnce(
        apiError(
          "INVALID_CREDENTIALS",
          "이메일 또는 비밀번호를 확인해 주세요.",
        ),
      )
      .mockRejectedValueOnce(
        apiError("INVALID_STATE", "아직 다른 회사에 소속된 계정입니다."),
      );
    const user = userEvent.setup();
    renderSignupPage();

    await connectExistingAccount(user);
    expect(
      await screen.findByText("이메일 또는 비밀번호를 확인해 주세요."),
    ).toBeInTheDocument();
    expect(screen.getByLabelText(/쓰던 계정의 이메일/)).toHaveValue(
      "former@teamwell.test",
    );
    const passwordInput = screen.getByLabelText(/^비밀번호\*?$/, {
      selector: "input",
    });
    expect(passwordInput).toHaveValue("");

    await user.type(passwordInput, PASSWORD);
    await user.click(
      screen.getByRole("button", { name: "본인 확인하고 연결하기" }),
    );
    expect(
      await screen.findByText("아직 다른 회사에 소속된 계정입니다."),
    ).toBeInTheDocument();
    expect(reaffiliate).not.toHaveBeenCalled();
  });

  it("UT-FE-AUTH-052 연결하다 가입 인증이 만료되면 첫 단계로 돌아가 이유를 알려 준다", async () => {
    vi.mocked(verifyReaffiliationIdentity).mockResolvedValue({
      accountProofToken: "fake-account-proof",
    });
    vi.mocked(reaffiliate).mockRejectedValue(
      apiError("AUTH_REQUIRED", "가입 인증이 만료되었습니다."),
    );
    const user = userEvent.setup();
    renderSignupPage();

    await connectExistingAccount(user);

    expect(
      await screen.findByText("가입 인증이 만료되었습니다."),
    ).toBeInTheDocument();
    expect(screen.getByLabelText(/기업코드/)).toBeInTheDocument();
  });
});
