import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import client from "../../api/client";
import { AuthContext } from "../../auth/AuthContext";
import ThemeProvider from "../../theme/ThemeProvider";
import CompanyListPage from "./CompanyListPage";

const originals = {
  get: client.get,
  post: client.post,
  patch: client.patch,
};

const WAITING = {
  companyId: 7,
  companyName: "가짜기업",
  businessNumber: "0000000001",
  companyCode: null,
  firstAdmin: { name: "가짜담당", email: "a@example.com", employeeNo: "A1" },
  invitationStatus: "SENT",
  signupStatus: "PENDING",
  createdAt: "2026-12-17T03:00:00Z",
};
const JOINED = {
  ...WAITING,
  companyCode: "TW-00AA-00AA",
  invitationStatus: null,
  signupStatus: "COMPLETED",
};

// 서버에 저장된 기업 한 곳. 수정·발송 응답을 흉내 낼 때 바꾼다.
let saved;

function serverError(code, message, fieldErrors) {
  return Object.assign(new Error(code), {
    response: { data: { error: { code, message, fieldErrors } } },
  });
}

async function openDetail(company) {
  saved = company;
  const user = userEvent.setup();
  render(
    <ThemeProvider>
      <AuthContext.Provider
        value={{ status: "authenticated", account: { role: "OPERATOR" } }}
      >
        <MemoryRouter initialEntries={["/ops/companies"]}>
          <CompanyListPage />
        </MemoryRouter>
      </AuthContext.Provider>
    </ThemeProvider>,
  );
  await user.click(await screen.findByRole("button", { name: "가짜기업" }));
  const dialog = within(await screen.findByRole("dialog"));
  await dialog.findByText("000-00-00001");
  return { user, dialog };
}

describe("기업 상세", () => {
  beforeEach(() => {
    // jsdom에는 <dialog>의 showModal이 없어서 열림만 흉내 낸다.
    HTMLDialogElement.prototype.showModal = vi.fn(function showModal() {
      this.open = true;
    });
    client.get = vi.fn(async (path) => ({
      data: {
        data:
          path === "/ops/companies"
            ? {
                items: [{ ...saved, firstAdminName: saved.firstAdmin.name }],
                page: 0,
                size: 10,
                totalCount: 1,
                totalPages: 1,
              }
            : saved,
      },
    }));
    client.patch = vi.fn(async (_path, changes) => {
      saved = { ...saved, ...changes };
      return { data: { data: saved } };
    });
    client.post = vi.fn(async () => {
      saved = { ...saved, invitationStatus: "SENT" };
      return { data: { data: {} } };
    });
  });

  afterEach(() => {
    Object.assign(client, originals);
    delete HTMLDialogElement.prototype.showModal;
  });

  it("UT-FE-OPS-015 가입 전 기업은 담당자 정보와 코드 발급 전 안내를 보여 준다", async () => {
    const { dialog } = await openDetail(WAITING);

    expect(client.get).toHaveBeenCalledWith("/ops/companies/7");
    expect(dialog.getByText("최초 담당자 등록 후 발급")).toBeInTheDocument();
    expect(dialog.getByText("a@example.com")).toBeInTheDocument();
    expect(dialog.getByText("A1")).toBeInTheDocument();
    expect(dialog.getByText("가입 대기")).toBeInTheDocument();
  });

  it("UT-FE-OPS-016 행의 빈 곳을 눌러도 상세가 열리고 닫으면 목록 조건을 유지한다", async () => {
    const { user } = await openDetail(WAITING);
    await user.click(screen.getByRole("button", { name: "닫기" }));
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    await user.selectOptions(
      screen.getByLabelText("가입 상태 필터"),
      "가입 대기",
    );

    await user.click(await screen.findByText("2026.12.17"));
    await screen.findByRole("dialog");
    await user.click(screen.getByRole("button", { name: "닫기" }));

    expect(screen.getByLabelText("가입 상태 필터")).toHaveValue("PENDING");
  });

  it("UT-FE-OPS-017 가입 완료 기업은 코드를 복사할 수 있고 초대 버튼이 없다", async () => {
    const { user, dialog } = await openDetail(JOINED);
    expect(
      dialog.queryByRole("button", { name: /초대/ }),
    ).not.toBeInTheDocument();

    await user.click(dialog.getByRole("button", { name: "기업코드 복사" }));

    expect(
      await dialog.findByText("기업코드를 복사했습니다."),
    ).toBeInTheDocument();
    expect(await navigator.clipboard.readText()).toBe("TW-00AA-00AA");
  });

  it("UT-FE-OPS-018 가입 완료 기업은 기업명만 수정할 수 있다", async () => {
    const { user, dialog } = await openDetail(JOINED);
    await user.click(dialog.getByRole("button", { name: "정보 수정" }));

    for (const label of [
      /사업자등록번호/,
      /담당자 이름/,
      /담당자 이메일/,
      /담당자 사원번호/,
    ]) {
      expect(dialog.getByLabelText(label)).toBeDisabled();
    }
    await user.type(dialog.getByLabelText(/기업명/), "2");
    await user.click(dialog.getByRole("button", { name: "저장" }));

    expect(
      await dialog.findByText("기업 정보를 저장했습니다."),
    ).toBeInTheDocument();
    expect(client.patch).toHaveBeenCalledWith("/ops/companies/7", {
      companyName: "가짜기업2",
    });
  });

  it("UT-FE-OPS-019 이메일을 바꾸면 미발송으로 바뀌고 초대 보내기로 발송한다", async () => {
    const { user, dialog } = await openDetail(WAITING);
    client.patch = vi.fn(async () => {
      saved = {
        ...saved,
        firstAdmin: { ...saved.firstAdmin, email: "b@example.com" },
        invitationStatus: "NOT_SENT",
      };
      return { data: { data: { invitationStatus: "NOT_SENT" } } };
    });
    await user.click(dialog.getByRole("button", { name: "정보 수정" }));
    const email = dialog.getByLabelText(/담당자 이메일/);
    await user.clear(email);
    await user.type(email, "b@example.com");
    await user.click(dialog.getByRole("button", { name: "저장" }));

    expect(await dialog.findByText("미발송")).toBeInTheDocument();
    expect(client.patch).toHaveBeenCalledWith("/ops/companies/7", {
      firstAdminEmail: "b@example.com",
    });
    expect(client.post).not.toHaveBeenCalled();

    await user.click(dialog.getByRole("button", { name: "초대 보내기" }));

    expect(client.post).toHaveBeenCalledWith("/ops/companies/7/invitation");
    expect(
      await dialog.findByText("초대 메일이 발송되었습니다."),
    ).toBeInTheDocument();
  });

  it("UT-FE-OPS-020 중복된 사업자등록번호면 입력값을 유지하고 칸 아래에 안내한다", async () => {
    const { user, dialog } = await openDetail(WAITING);
    client.patch = vi.fn(async () => {
      throw serverError(
        "DUPLICATE_RESOURCE",
        "이미 등록된 사업자등록번호입니다.",
      );
    });
    await user.click(dialog.getByRole("button", { name: "정보 수정" }));
    const number = dialog.getByLabelText(/사업자등록번호/);
    await user.clear(number);
    await user.type(number, "0000000002");
    await user.click(dialog.getByRole("button", { name: "저장" }));

    expect(
      await dialog.findByText("이미 등록된 사업자등록번호입니다."),
    ).toBeInTheDocument();
    expect(number).toHaveValue("000-00-00002");
  });

  it("UT-FE-OPS-021 수정하는 사이 담당자가 가입했으면 안내하고 최신 상태를 보여 준다", async () => {
    const { user, dialog } = await openDetail(WAITING);
    client.patch = vi.fn(async () => {
      saved = JOINED;
      throw serverError("INVALID_STATE", "기업명만 수정할 수 있습니다.");
    });
    await user.click(dialog.getByRole("button", { name: "정보 수정" }));
    await user.type(dialog.getByLabelText(/담당자 이름/), "2");
    await user.click(dialog.getByRole("button", { name: "저장" }));

    expect(
      await dialog.findByText("기업명만 수정할 수 있습니다."),
    ).toBeInTheDocument();
    expect(await dialog.findByText("TW-00AA-00AA")).toBeInTheDocument();
  });

  it("UT-FE-OPS-022 바뀐 항목이 없으면 요청하지 않는다", async () => {
    const { user, dialog } = await openDetail(WAITING);
    await user.click(dialog.getByRole("button", { name: "정보 수정" }));
    await user.click(dialog.getByRole("button", { name: "저장" }));

    await waitFor(() =>
      expect(dialog.getByText("변경된 항목이 없습니다.")).toBeInTheDocument(),
    );
    expect(client.patch).not.toHaveBeenCalled();
  });
});
