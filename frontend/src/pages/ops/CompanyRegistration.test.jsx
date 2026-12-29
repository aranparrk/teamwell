import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { afterEach, describe, expect, it, vi } from "vitest";
import client from "../../api/client";
import { AuthContext } from "../../auth/AuthContext";
import ThemeProvider from "../../theme/ThemeProvider";
import CompanyListPage from "./CompanyListPage";
import CompanyRegistrationPage from "./CompanyRegistrationPage";

const VALID = {
  valid: true,
  businessNumberAvailable: true,
  message: "등록 가능한 기업입니다.",
};
const REGISTERED = {
  companyId: 7,
  companyName: "가짜기업",
  invitationStatus: "SENT",
  signupStatus: "PENDING",
  companyCode: null,
};
const originalGet = client.get;
const originalPost = client.post;

// API 함수의 응답 꺼내기까지 확인하려고 함수가 아니라 서버 응답을 가짜로 만든다.
function mockServer({ validation = VALID, registration = REGISTERED } = {}) {
  client.post = vi.fn(async (path) => {
    const data = path.endsWith("/validation") ? validation : registration;
    if (data instanceof Error) {
      throw data;
    }
    return { data: { data } };
  });
  // 등록한 뒤 이동하는 기업 관리 화면의 목록
  client.get = vi.fn(async () => ({
    data: {
      data: {
        items: [
          {
            ...REGISTERED,
            ...registration,
            firstAdminName: "가짜담당",
            createdAt: "2026-12-17T03:00:00Z",
          },
        ],
        page: 0,
        size: 10,
        totalCount: 1,
        totalPages: 1,
      },
    },
  }));
}

function serverError(code, message) {
  return Object.assign(new Error(code), {
    response: { data: { error: { code, message } } },
  });
}

function renderPage() {
  render(
    <ThemeProvider>
      <AuthContext.Provider
        value={{ status: "authenticated", account: { role: "OPERATOR" } }}
      >
        <MemoryRouter initialEntries={["/ops/companies/new"]}>
          <Routes>
            <Route
              path="/ops/companies/new"
              element={<CompanyRegistrationPage />}
            />
            <Route path="/ops/companies" element={<CompanyListPage />} />
          </Routes>
        </MemoryRouter>
      </AuthContext.Provider>
    </ThemeProvider>,
  );
}

async function fillAndGoNext(user) {
  await user.type(screen.getByLabelText(/기업명/), "가짜기업");
  await user.type(screen.getByLabelText(/사업자등록번호/), "0000000001");
  await user.type(screen.getByLabelText(/담당자 이름/), "가짜담당");
  await user.type(screen.getByLabelText(/담당자 이메일/), "a@example.com");
  await user.type(screen.getByLabelText(/담당자 사원번호/), "A1");
  await user.click(screen.getByRole("button", { name: "다음" }));
}

describe("기업 등록", () => {
  afterEach(() => {
    client.get = originalGet;
    client.post = originalPost;
  });

  it("UT-FE-OPS-001 등록 가능한 번호면 담당자 확인 단계로 간다", async () => {
    mockServer();
    renderPage();
    await fillAndGoNext(userEvent.setup());

    expect(
      await screen.findByRole("button", { name: "초대 링크 보내기" }),
    ).toBeInTheDocument();
    expect(screen.getByText("a@example.com")).toBeInTheDocument();
  });

  it("UT-FE-OPS-002 필수값이 비면 칸마다 안내하고 요청하지 않는다", async () => {
    mockServer();
    renderPage();
    await userEvent.setup().click(screen.getByRole("button", { name: "다음" }));

    expect(screen.getAllByRole("alert")).toHaveLength(5);
    expect(client.post).not.toHaveBeenCalled();
  });

  it("UT-FE-OPS-003 번호를 123-45-67890 형식으로 보여 주고 숫자만 보낸다", async () => {
    mockServer();
    renderPage();
    await fillAndGoNext(userEvent.setup());

    expect(await screen.findByText("000-00-00001")).toBeInTheDocument();
    expect(client.post).toHaveBeenCalledWith(
      "/ops/companies/validation",
      expect.objectContaining({ businessNumber: "0000000001" }),
    );
  });

  it("UT-FE-OPS-004 중복 번호면 입력값을 유지하고 안내한다", async () => {
    mockServer({
      validation: serverError(
        "DUPLICATE_RESOURCE",
        "이미 등록된 사업자등록번호입니다.",
      ),
    });
    renderPage();
    await fillAndGoNext(userEvent.setup());

    expect(
      await screen.findByText("이미 등록된 사업자등록번호입니다."),
    ).toBeInTheDocument();
    expect(screen.getByLabelText(/기업명/)).toHaveValue("가짜기업");
    expect(screen.getByLabelText(/담당자 사원번호/)).toHaveValue("A1");
  });

  it("UT-FE-OPS-005 이전을 누르면 입력값이 유지된다", async () => {
    const user = userEvent.setup();
    mockServer();
    renderPage();
    await fillAndGoNext(user);
    await user.click(await screen.findByRole("button", { name: "이전" }));

    expect(screen.getByLabelText(/사업자등록번호/)).toHaveValue("000-00-00001");
    expect(screen.getByLabelText(/담당자 이메일/)).toHaveValue("a@example.com");
  });

  it("UT-FE-OPS-006 등록과 발송에 성공하면 기업 관리로 이동해 안내한다", async () => {
    const user = userEvent.setup();
    mockServer();
    renderPage();
    await fillAndGoNext(user);
    await user.click(
      await screen.findByRole("button", { name: "초대 링크 보내기" }),
    );

    expect(
      await screen.findByText("초대 메일이 발송되었습니다."),
    ).toBeInTheDocument();
    expect(screen.getByText("등록 기업 목록")).toBeInTheDocument();
  });

  it("UT-FE-OPS-007 메일 발송에 실패해도 기업 관리로 이동하고 다시 보낼 수 있다", async () => {
    const user = userEvent.setup();
    mockServer({
      registration: { ...REGISTERED, invitationStatus: "FAILED" },
    });
    renderPage();
    await fillAndGoNext(user);
    await user.click(
      await screen.findByRole("button", { name: "초대 링크 보내기" }),
    );
    expect(
      await screen.findByText(/초대 메일 발송에 실패했습니다/),
    ).toBeInTheDocument();
    await user.click(
      await screen.findByRole("button", { name: /다시 보내기/ }),
    );

    await waitFor(() =>
      expect(client.post).toHaveBeenLastCalledWith(
        "/ops/companies/7/invitation",
      ),
    );
    expect(
      await screen.findByText("초대 메일이 발송되었습니다."),
    ).toBeInTheDocument();
  });
});
