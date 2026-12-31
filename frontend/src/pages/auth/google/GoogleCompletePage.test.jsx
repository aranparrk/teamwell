import { StrictMode } from "react";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  exchangeGoogleResult,
  getTerms,
  reaffiliate,
  registerWithGoogle,
  startGoogleAuthorization,
} from "../../../api/authApi";
import { AuthContext } from "../../../auth/AuthContext";
import { ROLES } from "../../../auth/roles";
import ThemeProvider from "../../../theme/ThemeProvider";
import LoginPage from "../LoginPage";
import GoogleCompletePage from "./GoogleCompletePage";
import redirectToGoogle from "./redirectToGoogle";

// 서버와 Google을 부르지 않고 결과를 직접 정한다.
vi.mock("../../../api/authApi", () => ({
  exchangeGoogleResult: vi.fn(),
  getTerms: vi.fn(),
  reaffiliate: vi.fn(),
  registerWithGoogle: vi.fn(),
  startGoogleAuthorization: vi.fn(),
}));
vi.mock("./redirectToGoogle", () => ({ default: vi.fn() }));

const CONSENTS = [{ termCode: "SERVICE_TERMS", termVersion: "v0.2" }];
const SIGNUP_RESULT = {
  status: "SIGNUP_VERIFIED",
  purpose: "SIGNUP",
  signupToken: "fake-signup-token",
  registrationType: "EMPLOYEE",
  consents: CONSENTS,
  profile: null,
  googleProofToken: "fake-google-proof",
};

function apiError(code, message) {
  return { response: { data: { error: { code, message } } } };
}

function page(status, signIn) {
  return (
    <StrictMode>
      <ThemeProvider>
        <AuthContext.Provider
          value={{ status, account: null, signIn, signOut() {} }}
        >
          <MemoryRouter initialEntries={["/auth/google/complete"]}>
            <Routes>
              <Route
                path="/auth/google/complete"
                element={<GoogleCompletePage />}
              />
              <Route path="/login" element={<LoginPage />} />
              <Route path="/signup" element={<p>회원가입 화면</p>} />
              <Route path="/corp" element={<p>기업 관리 화면</p>} />
              <Route path="/me" element={<p>나의 건강 화면</p>} />
              <Route path="/my-page" element={<p>마이페이지 화면</p>} />
            </Routes>
          </MemoryRouter>
        </AuthContext.Provider>
      </ThemeProvider>
    </StrictMode>
  );
}

function renderPage(status = "anonymous") {
  const signIn = vi.fn();
  const view = render(page(status, signIn));
  return { signIn, changeStatus: (next) => view.rerender(page(next, signIn)) };
}

describe("Google 인증 완료 화면", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    getTerms.mockResolvedValue([
      {
        termCode: "SERVICE_TERMS",
        termVersion: "v0.2",
        title: "서비스 이용약관",
        content: "가짜 이용약관 본문",
        required: true,
      },
    ]);
  });

  it("UT-FE-AUTH-036 토큰 갱신이 끝난 뒤 결과를 한 번만 교환하고 로그인되면 역할의 첫 화면으로 간다", async () => {
    const login = { accessToken: "fake-access-token", role: ROLES.EMPLOYEE };
    exchangeGoogleResult.mockResolvedValue({
      status: "AUTHENTICATED",
      purpose: "LOGIN",
      login,
    });
    const { signIn, changeStatus } = renderPage("loading");
    expect(exchangeGoogleResult).not.toHaveBeenCalled();

    changeStatus("anonymous");

    expect(await screen.findByText("나의 건강 화면")).toBeInTheDocument();
    expect(exchangeGoogleResult).toHaveBeenCalledTimes(1);
    expect(signIn).toHaveBeenCalledWith(login);
  });

  it("UT-FE-AUTH-037 연결된 계정이 없으면 서버 문구와 로그인 링크를 보여 주고 로그인시키지 않는다", async () => {
    exchangeGoogleResult.mockRejectedValue(
      apiError("INVALID_CREDENTIALS", "연결된 계정이 없습니다."),
    );
    const { signIn } = renderPage();

    expect(
      await screen.findByText("연결된 계정이 없습니다."),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("link", { name: "로그인 화면으로 이동" }),
    ).toBeInTheDocument();
    expect(signIn).not.toHaveBeenCalled();
  });

  it("UT-FE-AUTH-038 가입 인증이 끝나면 바로 가입하고 로그인 화면에서 완료를 알린다", async () => {
    exchangeGoogleResult.mockResolvedValue(SIGNUP_RESULT);
    registerWithGoogle.mockResolvedValue({ accountId: 1 });
    renderPage();

    expect(
      await screen.findByText("가입이 완료되었습니다."),
    ).toBeInTheDocument();
    expect(registerWithGoogle).toHaveBeenCalledTimes(1);
    expect(registerWithGoogle).toHaveBeenCalledWith({
      signupToken: "fake-signup-token",
      googleProofToken: "fake-google-proof",
      consents: CONSENTS,
      profile: null,
    });
  });

  it("UT-FE-AUTH-039 가입하다 취소하면 동의한 약관을 채운 계정 만들기로 돌아가 다시 시도할 수 있다", async () => {
    const user = userEvent.setup();
    exchangeGoogleResult.mockResolvedValue({
      ...SIGNUP_RESULT,
      status: "CANCELLED",
      googleProofToken: null,
    });
    startGoogleAuthorization.mockResolvedValue({
      authorizationUrl: "https://accounts.google.test/auth",
    });
    renderPage();

    expect(
      await screen.findByText("Google 인증을 취소했어요."),
    ).toBeInTheDocument();
    expect(screen.getByLabelText("[필수] 서비스 이용약관")).toBeChecked();
    await user.click(screen.getByRole("button", { name: "Google로 가입" }));

    expect(startGoogleAuthorization).toHaveBeenCalledWith({
      purpose: "SIGNUP",
      signupToken: "fake-signup-token",
      consents: CONSENTS,
      profile: undefined,
    });
    expect(redirectToGoogle).toHaveBeenCalledWith(
      "https://accounts.google.test/auth",
    );
    expect(registerWithGoogle).not.toHaveBeenCalled();
  });

  it("UT-FE-AUTH-040 이미 쓰는 이메일이면 이유를 보여 주고, 약관이 바뀌었으면 동의를 새로 받는다", async () => {
    exchangeGoogleResult.mockResolvedValue({
      ...SIGNUP_RESULT,
      consents: [{ termCode: "SERVICE_TERMS", termVersion: "v0.1" }],
    });
    registerWithGoogle.mockRejectedValue(
      apiError("DUPLICATE_RESOURCE", "이미 사용 중인 이메일입니다."),
    );
    renderPage();

    expect(
      await screen.findByText("이미 사용 중인 이메일입니다."),
    ).toBeInTheDocument();
    expect(screen.getByLabelText("[필수] 서비스 이용약관")).not.toBeChecked();
    expect(
      screen.getByRole("button", { name: "Google로 가입" }),
    ).toBeDisabled();
  });

  it("UT-FE-AUTH-041 가입 증표가 만료되면 임직원은 회원가입 링크, 최초 담당자는 초대 메일 안내를 보여 준다", async () => {
    registerWithGoogle.mockRejectedValue(
      apiError("AUTH_REQUIRED", "인증이 만료되었습니다."),
    );
    exchangeGoogleResult.mockResolvedValueOnce(SIGNUP_RESULT);
    renderPage();
    expect(
      await screen.findByRole("link", { name: "회원가입 다시 하기" }),
    ).toBeInTheDocument();

    exchangeGoogleResult.mockResolvedValueOnce({
      ...SIGNUP_RESULT,
      registrationType: "FIRST_COMPANY_ADMIN",
      profile: { phoneNumber: "01000000000" },
    });
    renderPage();
    expect(
      await screen.findByText(/초대 메일에 있는 링크를 다시 눌러 주세요/),
    ).toBeInTheDocument();
  });

  it("UT-FE-AUTH-042 계정 연결이 끝나면 마이페이지로 가고, 취소하면 마이페이지 링크를 보여 준다", async () => {
    exchangeGoogleResult.mockResolvedValueOnce({
      status: "CANCELLED",
      purpose: "LINK",
    });
    renderPage("authenticated");
    expect(
      await screen.findByRole("link", { name: "마이페이지로 이동" }),
    ).toBeInTheDocument();

    exchangeGoogleResult.mockResolvedValueOnce({
      status: "LINKED",
      purpose: "LINK",
    });
    renderPage("authenticated");
    expect(await screen.findByText("마이페이지 화면")).toBeInTheDocument();
  });

  it("UT-FE-AUTH-053 Google로 본인 확인이 끝나면 바로 새 회사에 연결하고, 최초 담당자면 로그인되어 첫 화면으로 간다", async () => {
    const login = {
      accessToken: "fake-access-token",
      role: ROLES.COMPANY_ADMIN,
    };
    const profile = { phoneNumber: "01000000000" };
    exchangeGoogleResult.mockResolvedValue({
      status: "REAFFILIATION_VERIFIED",
      purpose: "REAFFILIATION",
      signupToken: "fake-signup-token",
      registrationType: "FIRST_COMPANY_ADMIN",
      profile,
      accountProofToken: "fake-account-proof",
    });
    reaffiliate.mockResolvedValue({ accountId: 1, login });
    const { signIn } = renderPage();

    expect(await screen.findByText("기업 관리 화면")).toBeInTheDocument();
    expect(reaffiliate).toHaveBeenCalledTimes(1);
    expect(reaffiliate).toHaveBeenCalledWith({
      signupToken: "fake-signup-token",
      accountProofToken: "fake-account-proof",
      profile,
    });
    expect(signIn).toHaveBeenCalledWith(login);
  });

  it("UT-FE-AUTH-054 재소속하다 Google을 취소하면 쓰던 계정 연결 단계로 돌아가 다시 시도할 수 있다", async () => {
    const user = userEvent.setup();
    exchangeGoogleResult.mockResolvedValue({
      status: "CANCELLED",
      purpose: "REAFFILIATION",
      signupToken: "fake-signup-token",
      registrationType: "EMPLOYEE",
      consents: null,
      profile: null,
    });
    startGoogleAuthorization.mockResolvedValue({
      authorizationUrl: "https://accounts.google.test/auth",
    });
    renderPage();

    expect(
      await screen.findByText("Google 인증을 취소했어요."),
    ).toBeInTheDocument();
    await user.click(
      screen.getByRole("button", { name: "Google로 확인하고 연결" }),
    );

    expect(startGoogleAuthorization).toHaveBeenCalledWith({
      purpose: "REAFFILIATION",
      signupToken: "fake-signup-token",
      profile: undefined,
    });
    expect(reaffiliate).not.toHaveBeenCalled();
  });
});
