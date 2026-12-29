import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { afterEach, describe, expect, it, vi } from "vitest";
import client from "../../api/client";
import { AuthContext } from "../../auth/AuthContext";
import ThemeProvider from "../../theme/ThemeProvider";
import CompanyListPage from "./CompanyListPage";

const originalGet = client.get;
const originalPost = client.post;

function company(companyId, overrides = {}) {
  return {
    companyId,
    companyName: `가짜기업${companyId}`,
    businessNumber: "0000000001",
    firstAdminName: "가짜담당",
    firstAdminEmail: "a@example.com",
    invitationStatus: "SENT",
    signupStatus: "PENDING",
    companyCode: null,
    createdAt: "2026-12-17T03:00:00Z",
    ...overrides,
  };
}

const COMPANIES = [
  company(1, {
    signupStatus: "COMPLETED",
    invitationStatus: null,
    companyCode: "TW-00AA-00AA",
  }),
  company(2),
  company(3, { invitationStatus: "FAILED" }),
  company(4, { invitationStatus: "EXPIRED" }),
  company(5, {
    invitationStatus: "NOT_SENT",
    firstAdminName: null,
    firstAdminEmail: null,
  }),
];

function mockList(items = COMPANIES, totalPages = 3) {
  client.get = vi.fn(async (_path, { params }) => ({
    data: {
      data: {
        items,
        page: params.page,
        size: params.size,
        totalCount: 25,
        totalPages,
      },
    },
  }));
}

function serverError(code, message) {
  return Object.assign(new Error(code), {
    response: { data: { error: { code, message } } },
  });
}

function lastParams() {
  return client.get.mock.lastCall[1].params;
}

function renderPage() {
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
}

async function findRow(name) {
  return (await screen.findByText(name)).closest("tr");
}

describe("기업 목록", () => {
  afterEach(() => {
    client.get = originalGet;
    client.post = originalPost;
  });

  it("UT-FE-OPS-008 기업마다 기업코드·담당자·등록일·가입 상태를 보여 준다", async () => {
    mockList();
    renderPage();

    const joined = within(await findRow("가짜기업1"));
    expect(joined.getByText("TW-00AA-00AA")).toBeInTheDocument();
    expect(joined.getByText("가짜담당")).toBeInTheDocument();
    expect(joined.getByText("2026.12.17")).toBeInTheDocument();
    expect(joined.getByText("가입 완료")).toBeInTheDocument();

    const waiting = within(await findRow("가짜기업2"));
    expect(waiting.getByText("미발급")).toBeInTheDocument();
    expect(waiting.getByText("가입 대기")).toBeInTheDocument();
    expect(
      within(await findRow("가짜기업4")).getByText("링크 만료"),
    ).toBeInTheDocument();
    expect(
      within(await findRow("가짜기업5")).getByText("미발송"),
    ).toBeInTheDocument();
    expect(client.get).toHaveBeenCalledWith("/ops/companies", {
      params: {
        keyword: "",
        status: "ALL",
        inviteStatus: "ALL",
        page: 0,
        size: 10,
      },
    });
  });

  it("UT-FE-OPS-009 초대 필요를 고를 때만 하위 필터를 보여 주고 다른 상태로 바꾸면 초기화한다", async () => {
    const user = userEvent.setup();
    mockList();
    renderPage();
    await findRow("가짜기업1");
    expect(screen.queryByLabelText("초대 상태 필터")).not.toBeInTheDocument();

    const statusFilter = screen.getByLabelText("가입 상태 필터");
    await user.selectOptions(statusFilter, "초대 필요");
    await user.selectOptions(
      screen.getByLabelText("초대 상태 필터"),
      "발송 실패",
    );
    await waitFor(() =>
      expect(lastParams()).toMatchObject({
        status: "INVITE_REQUIRED",
        inviteStatus: "FAILED",
      }),
    );

    await user.selectOptions(statusFilter, "가입 대기");
    expect(screen.queryByLabelText("초대 상태 필터")).not.toBeInTheDocument();
    await waitFor(() =>
      expect(lastParams()).toMatchObject({
        status: "PENDING",
        inviteStatus: "ALL",
      }),
    );
  });

  it("UT-FE-OPS-010 검색어를 바꾸면 1페이지부터 다시 조회한다", async () => {
    const user = userEvent.setup();
    mockList();
    renderPage();
    await user.click(await screen.findByRole("button", { name: "2페이지" }));
    await waitFor(() => expect(lastParams().page).toBe(1));

    await user.type(screen.getByLabelText("기업 검색"), "000-00-00001");

    await waitFor(() =>
      expect(lastParams()).toMatchObject({ keyword: "000-00-00001", page: 0 }),
    );
  });

  it("UT-FE-OPS-011 발송 실패한 기업만 다시 보낼 수 있고 보낸 뒤 목록을 새로 받는다", async () => {
    mockList();
    client.post = vi.fn(async () => ({ data: { data: {} } }));
    renderPage();
    await findRow("가짜기업3");
    const resendButtons = screen.getAllByRole("button", {
      name: /다시 보내기/,
    });
    expect(resendButtons).toHaveLength(1);
    const calls = client.get.mock.calls.length;

    await userEvent.setup().click(resendButtons[0]);

    expect(
      await screen.findByText("초대 메일이 발송되었습니다."),
    ).toBeInTheDocument();
    expect(client.post).toHaveBeenCalledWith("/ops/companies/3/invitation");
    await waitFor(() => expect(client.get.mock.calls.length).toBe(calls + 1));
  });

  it("UT-FE-OPS-012 다시 보내기에 실패하면 서버 문구를 보여 준다", async () => {
    mockList();
    client.post = vi.fn(async () => {
      throw serverError(
        "RATE_LIMITED",
        "마지막 발송 후 3분이 지나야 다시 보낼 수 있습니다.",
      );
    });
    renderPage();
    await userEvent
      .setup()
      .click(await screen.findByRole("button", { name: /다시 보내기/ }));

    expect(
      await screen.findByText(
        "마지막 발송 후 3분이 지나야 다시 보낼 수 있습니다.",
      ),
    ).toBeInTheDocument();
  });

  it("UT-FE-OPS-013 조회에 실패하면 다시 시도할 수 있다", async () => {
    client.get = vi.fn(async () => {
      throw serverError("INTERNAL_ERROR", "서버 오류가 발생했습니다.");
    });
    renderPage();
    const retry = await screen.findByRole("button", { name: "다시 시도" });
    expect(screen.getByText("서버 오류가 발생했습니다.")).toBeInTheDocument();

    mockList();
    await userEvent.setup().click(retry);

    expect(await screen.findByText("가짜기업1")).toBeInTheDocument();
  });

  it("UT-FE-OPS-014 조건에 맞는 기업이 없으면 빈 목록을 안내한다", async () => {
    mockList([], 0);
    renderPage();

    expect(
      await screen.findByText("조건에 맞는 기업이 없습니다."),
    ).toBeInTheDocument();
  });
});
