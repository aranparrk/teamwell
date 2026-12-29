import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { beforeAll, beforeEach, describe, expect, it, vi } from "vitest";
import { agreeToTerms, getTermConsents, getTerms } from "../../../api/authApi";
import { AuthContext } from "../../../auth/AuthContext";
import TermReconsentPrompt from "./TermReconsentPrompt";

// 서버를 부르지 않고 약관 API 결과를 직접 정한다.
vi.mock("../../../api/authApi", () => ({
  getTermConsents: vi.fn(),
  getTerms: vi.fn(),
  agreeToTerms: vi.fn(),
}));

const DIALOG_TITLE = "약관 동의가 필요해요";
const TERMS = [
  {
    termCode: "SERVICE_TERMS",
    termVersion: "v9.1",
    title: "예시 이용약관",
    content: "예시 이용약관 본문",
    required: true,
  },
  {
    termCode: "PRIVACY_COLLECTION",
    termVersion: "v9.1",
    title: "예시 개인정보 동의",
    content: "예시 개인정보 본문",
    required: true,
  },
];

function consents(agreedCodes) {
  const items = TERMS.map(({ termCode, termVersion, title, required }) => {
    const agreed = agreedCodes.includes(termCode);
    return {
      termCode,
      termVersion,
      title,
      required,
      agreed,
      agreedAt: agreed ? "2027-01-15T01:00:00Z" : null,
    };
  });
  return { allRequiredAgreed: items.every(({ agreed }) => agreed), items };
}

function renderPrompt({ account, path = "/me", signOut = vi.fn() }) {
  render(
    <AuthContext.Provider
      value={{
        status: account ? "authenticated" : "anonymous",
        account,
        signOut,
      }}
    >
      <MemoryRouter initialEntries={[path]}>
        <TermReconsentPrompt />
      </MemoryRouter>
    </AuthContext.Provider>,
  );
}

function createCancelEvent() {
  return new Event("cancel", { cancelable: true });
}

const EMPLOYEE = { accountId: 3, role: "EMPLOYEE" };

describe("로그인 후 약관 재동의", () => {
  beforeAll(() => {
    // jsdom에는 <dialog>의 showModal이 없어서 열림만 흉내 낸다.
    HTMLDialogElement.prototype.showModal = function showModal() {
      this.open = true;
    };
  });

  beforeEach(() => {
    vi.clearAllMocks();
    getTerms.mockResolvedValue(TERMS);
  });

  it("UT-FE-AUTH-045 동의하지 않은 약관만 보여 주고, 필수를 체크해야 동의할 수 있으며 저장하면 창이 닫힌다", async () => {
    const user = userEvent.setup();
    getTermConsents.mockResolvedValue(consents(["SERVICE_TERMS"]));
    agreeToTerms.mockResolvedValue([]);
    renderPrompt({ account: EMPLOYEE });

    expect(await screen.findByText("예시 개인정보 본문")).toBeInTheDocument();
    expect(screen.queryByText("예시 이용약관 본문")).not.toBeInTheDocument();
    const agreeButton = screen.getByRole("button", { name: "동의하기" });
    expect(agreeButton).toBeDisabled();

    await user.click(screen.getByLabelText("[필수] 예시 개인정보 동의"));
    await user.click(agreeButton);

    expect(agreeToTerms).toHaveBeenCalledWith([
      { termCode: "PRIVACY_COLLECTION", termVersion: "v9.1" },
    ]);
    await waitFor(() =>
      expect(screen.queryByText(DIALOG_TITLE)).not.toBeInTheDocument(),
    );
  });

  it("UT-FE-AUTH-046 이미 모두 동의했거나 로그인 전이거나 현황 조회에 실패하면 창을 띄우지 않는다", async () => {
    const consoleError = vi
      .spyOn(console, "error")
      .mockImplementation(() => {});
    renderPrompt({ account: null });
    expect(getTermConsents).not.toHaveBeenCalled();

    getTermConsents.mockResolvedValueOnce(
      consents(["SERVICE_TERMS", "PRIVACY_COLLECTION"]),
    );
    renderPrompt({ account: EMPLOYEE });
    getTermConsents.mockRejectedValueOnce(new Error("예시 실패"));
    renderPrompt({ account: EMPLOYEE });

    await waitFor(() => expect(consoleError).toHaveBeenCalled());
    expect(getTermConsents).toHaveBeenCalledTimes(2);
    expect(screen.queryByText(DIALOG_TITLE)).not.toBeInTheDocument();
    consoleError.mockRestore();
  });

  it("UT-FE-AUTH-047 동의하지 않고는 창을 닫을 수 없고, 로그아웃을 누르면 저장하지 않고 로그아웃한다", async () => {
    const user = userEvent.setup();
    const signOut = vi.fn().mockResolvedValue(undefined);
    getTermConsents.mockResolvedValue(consents([]));
    renderPrompt({ account: EMPLOYEE, path: "/my-page", signOut });

    await screen.findByText("예시 이용약관 본문");
    expect(
      screen.queryByRole("button", { name: /나중에|닫기/ }),
    ).not.toBeInTheDocument();
    // Esc를 누르면 브라우저가 cancel 이벤트를 보낸다. 막혔으면 false가 나온다.
    expect(fireEvent(screen.getByRole("dialog"), createCancelEvent())).toBe(
      false,
    );

    await user.click(screen.getByRole("button", { name: "로그아웃" }));

    expect(signOut).toHaveBeenCalledTimes(1);
    expect(agreeToTerms).not.toHaveBeenCalled();
  });

  it("UT-FE-AUTH-048 동의하는 사이 약관이 또 바뀌면 안내하고 새 약관을 다시 불러와 체크를 비운다", async () => {
    const user = userEvent.setup();
    getTermConsents.mockResolvedValue(consents(["SERVICE_TERMS"]));
    agreeToTerms.mockRejectedValue({
      response: {
        data: {
          error: {
            code: "CONSENT_VERSION_MISMATCH",
            message: "예시 약관 변경 안내",
          },
        },
      },
    });
    renderPrompt({ account: EMPLOYEE });
    await user.click(await screen.findByLabelText("[필수] 예시 개인정보 동의"));

    getTerms.mockResolvedValue([
      TERMS[0],
      { ...TERMS[1], termVersion: "v9.2", content: "또 바뀐 본문" },
    ]);
    await user.click(screen.getByRole("button", { name: "동의하기" }));

    expect(await screen.findByText("또 바뀐 본문")).toBeInTheDocument();
    expect(screen.getByText("예시 약관 변경 안내")).toBeInTheDocument();
    expect(
      screen.getByLabelText("[필수] 예시 개인정보 동의"),
    ).not.toBeChecked();
  });
});
