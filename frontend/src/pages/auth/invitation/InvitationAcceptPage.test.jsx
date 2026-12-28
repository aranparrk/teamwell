import { act, fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { getTerms, register, verifyInvitation } from "../../../api/authApi";
import { AuthContext } from "../../../auth/AuthContext";
import ThemeProvider from "../../../theme/ThemeProvider";
import LoginPage from "../LoginPage";
import InvitationAcceptPage from "./InvitationAcceptPage";

// 서버를 부르지 않고 초대 확인·가입 API 결과를 직접 정한다.
vi.mock("../../../api/authApi", () => ({
  login: vi.fn(),
  verifyInvitation: vi.fn(),
  getTerms: vi.fn(),
  register: vi.fn(),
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
];

function validInvitation(seconds) {
  return {
    status: "VALID",
    companyName: "초대기업(가짜)",
    name: "테스트담당",
    employeeNo: "UT-ADMIN",
    invitedEmailMasked: "u***@teamwell.test",
    missingFields: ["phoneNumber", "department"],
    signupToken: "fake-signup-token",
    expiresAt: new Date(Date.now() + seconds * 1000).toISOString(),
  };
}

function renderInvitationPage() {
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
        <MemoryRouter
          initialEntries={["/invitation/accept?token=fake-invitation-token"]}
        >
          <Routes>
            <Route
              path="/invitation/accept"
              element={<InvitationAcceptPage />}
            />
            <Route path="/login" element={<LoginPage />} />
          </Routes>
        </MemoryRouter>
      </AuthContext.Provider>
    </ThemeProvider>,
  );
}

async function fillProfile(user) {
  await user.type(await screen.findByLabelText(/휴대전화 번호/), "01000000098");
  await user.type(screen.getByLabelText(/부서/), "인사팀");
  await user.click(screen.getByRole("button", { name: "다음" }));
}

async function submitAccount(user) {
  await user.type(await screen.findByLabelText(/이메일/), "new@teamwell.test");
  await user.type(
    screen.getByLabelText(/^비밀번호\*?$/, { selector: "input" }),
    PASSWORD,
  );
  await user.type(
    screen.getByLabelText(/비밀번호 확인/, { selector: "input" }),
    PASSWORD,
  );
  await user.click(screen.getByLabelText("모두 동의합니다"));
  await user.click(screen.getByRole("button", { name: "가입하기" }));
}

describe("최초 인사 담당자 초대 가입 화면", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(verifyInvitation).mockResolvedValue(validInvitation(1800));
    vi.mocked(getTerms).mockResolvedValue(TERMS);
    vi.mocked(register).mockResolvedValue({ accountId: 1 });
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it("UT-FE-AUTH-019 비어 있는 명부 칸만 입력하고 가입하면 로그인 화면으로 가서 완료를 알린다", async () => {
    const user = userEvent.setup();
    renderInvitationPage();

    expect(await screen.findByText("초대기업(가짜)")).toBeInTheDocument();
    expect(screen.queryByLabelText(/생년월일/)).not.toBeInTheDocument();
    await fillProfile(user);
    await submitAccount(user);

    expect(
      await screen.findByText("가입이 완료되었습니다."),
    ).toBeInTheDocument();
    expect(verifyInvitation).toHaveBeenCalledWith("fake-invitation-token");
    expect(register).toHaveBeenCalledWith({
      signupToken: "fake-signup-token",
      email: "new@teamwell.test",
      password: PASSWORD,
      passwordConfirmation: PASSWORD,
      consents: [{ termCode: "SERVICE_TERMS", termVersion: "v0.2" }],
      profile: { phoneNumber: "01000000098", department: "인사팀" },
    });
  });

  it("UT-FE-AUTH-020 명부 칸을 비우면 다음 단계로 가지 않고 칸별 안내를 보여 준다", async () => {
    const user = userEvent.setup();
    renderInvitationPage();

    await user.click(await screen.findByRole("button", { name: "다음" }));

    expect(
      screen.getByText("휴대전화 번호 칸을 채워 주세요."),
    ).toBeInTheDocument();
    expect(screen.getByText("부서 칸을 채워 주세요.")).toBeInTheDocument();
    expect(getTerms).not.toHaveBeenCalled();
  });

  it.each([
    ["021", "EXPIRED", /초대 링크가 만료되었습니다/],
    ["022", "REVOKED", /이 초대 링크는 취소되었습니다/],
    ["023", "USED", /이미 사용된 초대 링크입니다/],
    ["024", "INVALID", /초대 링크를 확인할 수 없습니다/],
  ])(
    "UT-FE-AUTH-%s 링크 상태가 %s이면 이유를 알리고 입력 칸을 보여 주지 않는다",
    async (_, status, message) => {
      vi.mocked(verifyInvitation).mockResolvedValue({ status });
      renderInvitationPage();

      expect(await screen.findByText(message)).toBeInTheDocument();
      expect(
        screen.queryByRole("button", { name: "다음" }),
      ).not.toBeInTheDocument();
    },
  );

  it("UT-FE-AUTH-025 작성 중에 링크가 만료되면 입력값은 두고 다음 버튼을 막는다", async () => {
    vi.useFakeTimers();
    vi.mocked(verifyInvitation).mockResolvedValue(validInvitation(60));
    renderInvitationPage();
    await act(async () => {});
    fireEvent.change(screen.getByLabelText(/부서/), {
      target: { value: "인사팀" },
    });

    await act(async () => vi.advanceTimersByTime(60_000));

    expect(screen.getByText(/초대 링크가 만료되었습니다/)).toBeInTheDocument();
    expect(screen.getByLabelText(/부서/)).toHaveValue("인사팀");
    expect(screen.getByRole("button", { name: "다음" })).toBeDisabled();
  });

  it("UT-FE-AUTH-026 서버가 명부 칸을 거절하면 앞 단계로 돌아가 그 칸에 안내를 보여 준다", async () => {
    const user = userEvent.setup();
    vi.mocked(register).mockRejectedValue({
      response: {
        data: {
          error: {
            code: "VALIDATION_FAILED",
            message: "입력값을 확인해 주세요.",
            fieldErrors: [
              {
                field: "profile.phoneNumber",
                message: "휴대전화 번호를 확인해 주세요.",
              },
            ],
          },
        },
      },
    });
    renderInvitationPage();

    await fillProfile(user);
    await submitAccount(user);

    expect(
      await screen.findByText("휴대전화 번호를 확인해 주세요."),
    ).toBeInTheDocument();
    expect(screen.getByLabelText(/휴대전화 번호/)).toHaveValue("01000000098");
    expect(screen.getByLabelText(/부서/)).toHaveValue("인사팀");
  });
});
