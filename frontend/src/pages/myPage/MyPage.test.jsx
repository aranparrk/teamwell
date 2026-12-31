import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  agreeToTerms,
  changePassword,
  getMe,
  getTermConsents,
  getTerms,
  startGoogleAuthorization,
} from "../../api/authApi";
import { getMyProfile } from "../../api/myProfileApi";
import { AuthContext } from "../../auth/AuthContext";
import redirectToGoogle from "../auth/google/redirectToGoogle";
import AppRoutes from "../../routes/AppRoutes";
import ThemeProvider from "../../theme/ThemeProvider";

// 서버를 부르지 않고 내 정보·비밀번호 변경 API 결과를 직접 정한다.
vi.mock("../../api/notificationApi", () => ({
  getNotifications: vi.fn(async () => ({
    items: [],
    totalCount: 0,
    totalPages: 0,
  })),
}));
vi.mock("../../api/notificationSocket", () => ({
  connectNotifications: vi.fn(() => () => {}),
}));
vi.mock("../../api/authApi", () => ({
  getMe: vi.fn(),
  changePassword: vi.fn(),
  startGoogleAuthorization: vi.fn(),
  getTermConsents: vi.fn(),
  getTerms: vi.fn(),
  agreeToTerms: vi.fn(),
}));
vi.mock("../../api/myProfileApi", () => ({ getMyProfile: vi.fn() }));
vi.mock("../auth/google/redirectToGoogle", () => ({ default: vi.fn() }));

const CURRENT_PASSWORD = "fake-current-password-for-test";
const NEW_PASSWORD = "fake-new-password-for-test";
const EMPLOYEE = {
  accountId: 3,
  email: "employee1@teamwell.test",
  role: "EMPLOYEE",
  employeeId: 3,
  name: "테스트직원일",
  companyName: "테스트기업(가짜)",
  phoneNumber: "01000000003",
  passwordConfigured: true,
  googleLinked: false,
};
const OPERATOR = {
  accountId: 1,
  email: "operator@teamwell.test",
  role: "OPERATOR",
  employeeId: null,
  name: null,
  companyName: null,
  phoneNumber: null,
  passwordConfigured: true,
  googleLinked: false,
};

function apiError(code, message) {
  return { response: { data: { error: { code, message } } } };
}

function renderAt(path, { accountId, role }) {
  render(
    <ThemeProvider>
      <AuthContext.Provider
        value={{
          status: "authenticated",
          account: { accountId, role },
          signIn() {},
          signOut: async () => {},
        }}
      >
        <MemoryRouter initialEntries={[path]}>
          <AppRoutes />
        </MemoryRouter>
      </AuthContext.Provider>
    </ThemeProvider>,
  );
}

function getInput(label) {
  return screen.getByLabelText(label, { selector: "input" });
}

async function submitPasswords(user, current, next, confirmation = next) {
  await screen.findByRole("heading", { name: "비밀번호 변경" });
  await user.type(getInput(/현재 비밀번호/), current);
  await user.type(getInput(/^새 비밀번호\*?$/), next);
  await user.type(getInput(/새 비밀번호 확인/), confirmation);
  await user.click(screen.getByRole("button", { name: "비밀번호 변경" }));
}

describe("마이페이지", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    getMe.mockResolvedValue(EMPLOYEE);
    getTermConsents.mockResolvedValue({ allRequiredAgreed: true, items: [] });
    getMyProfile.mockResolvedValue({ employeeNo: "TEST-0003" });
  });

  it("UT-FE-AUTH-027 헤더의 이름을 누르면 마이페이지가 열리고 내 정보와 휴대전화 변경 안내가 보인다", async () => {
    const user = userEvent.setup();
    getMe.mockResolvedValue({ ...EMPLOYEE, role: "COMPANY_ADMIN" });
    renderAt("/corp", { accountId: 3, role: "COMPANY_ADMIN" });

    await user.click(
      await screen.findByRole("button", {
        name: "테스트직원일 인사 담당자 마이페이지",
      }),
    );

    expect(
      await screen.findByText("employee1@teamwell.test"),
    ).toBeInTheDocument();
    expect(screen.getByText("테스트기업(가짜)")).toBeInTheDocument();
    expect(screen.getByText("010-0000-0003")).toBeInTheDocument();
    expect(
      screen.getByText("변경은 인사 담당자에게 요청해 주세요."),
    ).toBeInTheDocument();
  });

  it("UT-FE-AUTH-028 운영자는 이메일과 역할만 보이고 이름·기업·휴대전화 칸이 없다", async () => {
    getMe.mockResolvedValue(OPERATOR);
    renderAt("/my-page", OPERATOR);

    expect(
      await screen.findByRole("heading", { name: "내 정보" }),
    ).toBeInTheDocument();
    expect(screen.queryByText("소속 기업")).not.toBeInTheDocument();
    expect(screen.queryByText("휴대전화")).not.toBeInTheDocument();
    expect(
      screen.queryByRole("heading", { name: "명부 정보" }),
    ).not.toBeInTheDocument();
    expect(getMyProfile).not.toHaveBeenCalled();
  });

  it("UT-FE-AUTH-029 비밀번호가 없는 Google 전용 계정이면 비밀번호 변경을 숨긴다", async () => {
    getMe.mockResolvedValue({ ...EMPLOYEE, passwordConfigured: false });
    renderAt("/my-page", EMPLOYEE);

    expect(
      await screen.findByRole("heading", { name: "내 정보" }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole("heading", { name: "비밀번호 변경" }),
    ).not.toBeInTheDocument();
  });

  it("UT-FE-AUTH-030 비밀번호를 바꾸면 완료를 알리고 입력 칸을 비운다", async () => {
    const user = userEvent.setup();
    changePassword.mockResolvedValue();
    renderAt("/my-page", EMPLOYEE);

    await submitPasswords(user, CURRENT_PASSWORD, NEW_PASSWORD);

    expect(
      await screen.findByText(/비밀번호를 변경했어요/),
    ).toBeInTheDocument();
    expect(changePassword).toHaveBeenCalledWith({
      currentPassword: CURRENT_PASSWORD,
      newPassword: NEW_PASSWORD,
      passwordConfirmation: NEW_PASSWORD,
    });
    expect(getInput(/현재 비밀번호/)).toHaveValue("");
    expect(getInput(/^새 비밀번호\*?$/)).toHaveValue("");
  });

  it("UT-FE-AUTH-031 새 비밀번호가 짧거나 현재와 같거나 확인이 다르면 안내하고 서버에 보내지 않는다", async () => {
    const user = userEvent.setup();
    renderAt("/my-page", EMPLOYEE);

    await submitPasswords(user, CURRENT_PASSWORD, "a".repeat(14), "b");
    expect(
      screen.getByText("비밀번호를 15자 이상 입력해 주세요."),
    ).toBeInTheDocument();
    expect(
      screen.getByText("비밀번호가 일치하지 않습니다."),
    ).toBeInTheDocument();

    await user.clear(getInput(/^새 비밀번호\*?$/));
    await user.type(getInput(/^새 비밀번호\*?$/), CURRENT_PASSWORD);
    await user.click(screen.getByRole("button", { name: "비밀번호 변경" }));
    expect(
      screen.getByText("현재 비밀번호와 다른 비밀번호를 입력해 주세요."),
    ).toBeInTheDocument();
    expect(changePassword).not.toHaveBeenCalled();
  });

  it("UT-FE-AUTH-032 현재 비밀번호가 틀리면 그 칸에 안내하고 입력값은 남긴다", async () => {
    const user = userEvent.setup();
    changePassword.mockRejectedValue(
      apiError("INVALID_CREDENTIALS", "현재 비밀번호를 확인해 주세요."),
    );
    renderAt("/my-page", EMPLOYEE);

    await submitPasswords(user, "fake-wrong-password", NEW_PASSWORD);

    expect(
      await screen.findByText("현재 비밀번호를 확인해 주세요."),
    ).toBeInTheDocument();
    expect(getInput(/현재 비밀번호/)).toBeInvalid();
    expect(getInput(/^새 비밀번호\*?$/)).toHaveValue(NEW_PASSWORD);
  });

  it("UT-FE-AUTH-033 내 정보를 불러오지 못하면 이유를 알리고 다시 시도할 수 있다", async () => {
    const user = userEvent.setup();
    getMe.mockRejectedValue(
      apiError("INTERNAL_ERROR", "요청을 처리하는 중 오류가 발생했습니다."),
    );
    renderAt("/my-page", EMPLOYEE);
    expect(
      await screen.findByText("요청을 처리하는 중 오류가 발생했습니다."),
    ).toBeInTheDocument();

    getMe.mockResolvedValue(EMPLOYEE);
    await user.click(screen.getByRole("button", { name: "다시 시도" }));

    expect(
      await screen.findByRole("heading", { name: "내 정보" }),
    ).toBeInTheDocument();
  });

  it("UT-FE-AUTH-043 Google 연결은 현재 비밀번호를 확인한 뒤 Google로 보내고, 틀리면 그 칸에 안내한다", async () => {
    const user = userEvent.setup();
    getMe.mockResolvedValue({ ...EMPLOYEE, googleLinked: false });
    startGoogleAuthorization
      .mockRejectedValueOnce(
        apiError("INVALID_CREDENTIALS", "현재 비밀번호가 올바르지 않습니다."),
      )
      .mockResolvedValueOnce({
        authorizationUrl: "https://accounts.google.test/auth",
      });
    renderAt("/my-page", EMPLOYEE);

    await user.click(
      await screen.findByRole("button", { name: "Google 계정 연결" }),
    );
    expect(startGoogleAuthorization).not.toHaveBeenCalled();
    const passwordInput = document.querySelector("#google-link-password");
    await user.type(passwordInput, CURRENT_PASSWORD);
    const submitButton = screen.getByRole("button", {
      name: "확인하고 Google로 이동",
    });
    await user.click(submitButton);
    expect(
      await screen.findByText("현재 비밀번호가 올바르지 않습니다."),
    ).toBeInTheDocument();
    expect(redirectToGoogle).not.toHaveBeenCalled();

    await user.click(submitButton);
    expect(startGoogleAuthorization).toHaveBeenLastCalledWith({
      purpose: "LINK",
      currentPassword: CURRENT_PASSWORD,
    });
    expect(redirectToGoogle).toHaveBeenCalledWith(
      "https://accounts.google.test/auth",
    );
  });

  it("UT-FE-AUTH-044 이미 Google이 연결돼 있으면 연결됨으로 보이고 연결 버튼이 없다", async () => {
    getMe.mockResolvedValue({ ...EMPLOYEE, googleLinked: true });
    renderAt("/my-page", EMPLOYEE);

    expect(await screen.findByText(/연결됨/)).toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Google 계정 연결" }),
    ).not.toBeInTheDocument();
  });

  it("UT-FE-AUTH-049 약관마다 동의한 한국 시각이 보이고, 동의가 필요한 약관은 여기서 동의하면 내역이 바뀐다", async () => {
    // jsdom에는 <dialog>의 showModal이 없어서 열림만 흉내 낸다.
    HTMLDialogElement.prototype.showModal = function showModal() {
      this.open = true;
    };
    const user = userEvent.setup();
    const agreedTerm = {
      termCode: "SERVICE_TERMS",
      termVersion: "v9.1",
      title: "예시 이용약관",
      required: true,
      agreed: true,
      agreedAt: "2027-01-14T16:00:00Z",
    };
    const pendingTerm = {
      ...agreedTerm,
      termCode: "PRIVACY_COLLECTION",
      title: "예시 개인정보 동의",
      agreed: false,
      agreedAt: null,
    };
    getTermConsents.mockResolvedValue({
      allRequiredAgreed: false,
      items: [agreedTerm, pendingTerm],
    });
    getTerms.mockResolvedValue([
      { ...agreedTerm, content: "예시 이용약관 본문" },
      { ...pendingTerm, content: "예시 개인정보 본문" },
    ]);
    agreeToTerms.mockResolvedValue([]);
    renderAt("/my-page", EMPLOYEE);

    expect(
      await screen.findByText("v9.1 · 2027-01-15 01:00 동의"),
    ).toBeInTheDocument();
    expect(screen.getByText("동의 필요")).toBeInTheDocument();
    await user.click(
      screen.getByRole("button", { name: "약관 확인하고 동의하기" }),
    );
    await user.click(await screen.findByRole("checkbox"));
    getTermConsents.mockResolvedValue({
      allRequiredAgreed: true,
      items: [
        agreedTerm,
        { ...pendingTerm, agreed: true, agreedAt: "2027-01-15T01:00:00Z" },
      ],
    });
    await user.click(screen.getByRole("button", { name: "동의하기" }));

    expect(await screen.findByText("약관에 동의했어요.")).toBeInTheDocument();
    expect(
      await screen.findByText("v9.1 · 2027-01-15 10:00 동의"),
    ).toBeInTheDocument();
    expect(screen.queryByText("동의 필요")).not.toBeInTheDocument();
  });
});
