import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import client from "../../api/client";
import OpsDashboardPage from "./OpsDashboardPage";

const originalGet = client.get;
const originalPost = client.post;

const METRICS = "/ops/dashboard/metrics";
const TRENDS = "/ops/dashboard/usage-trends";
const RECENT = "/ops/dashboard/recent-companies";
const COMPANIES = "/ops/companies";

let responses;

function trends(...counts) {
  return counts.map((registeredAccountCount, index) => ({
    yearMonth: `2026-${String(index + 7).padStart(2, "0")}`,
    registeredAccountCount,
  }));
}

function recentCompany(companyId, signupStatus, invitationStatus) {
  return {
    companyId,
    companyName: `최근기업${companyId}`,
    createdAt: "2026-12-17T03:00:00Z",
    signupStatus,
    invitationStatus,
  };
}

function inviteRequired(...statuses) {
  return {
    items: statuses.map((invitationStatus, index) => ({
      companyId: index + 1,
      companyName: `조치기업${index + 1}`,
      invitationStatus,
    })),
    totalCount: statuses.length,
  };
}

function serverError(code, message) {
  return Object.assign(new Error(code), {
    response: { data: { error: { code, message } } },
  });
}

function renderPage() {
  render(
    <MemoryRouter initialEntries={["/ops"]}>
      <Routes>
        <Route path="/ops" element={<OpsDashboardPage />} />
        <Route path="/ops/companies" element={<p>기업 목록 화면</p>} />
      </Routes>
    </MemoryRouter>,
  );
}

async function findStat(label) {
  const heading = await screen.findByRole("heading", { name: label });
  return heading.parentElement;
}

describe("운영 대시보드", () => {
  beforeEach(() => {
    responses = {
      [METRICS]: {
        totalCompanies: 12,
        pendingCompanies: 4,
        actionRequiredCompanies: 3,
      },
      [TRENDS]: trends(0, 10, 20, 30, 40, 45),
      [RECENT]: [
        recentCompany(1, "COMPLETED", null),
        recentCompany(2, "PENDING", "SENT"),
        recentCompany(3, "PENDING", "EXPIRED"),
      ],
      [COMPANIES]: inviteRequired("NOT_SENT", "FAILED", "EXPIRED"),
    };
    client.get = vi.fn(async (path) => {
      if (responses[path] instanceof Error) throw responses[path];
      return { data: { data: responses[path] } };
    });
  });

  afterEach(() => {
    client.get = originalGet;
    client.post = originalPost;
  });

  it("UT-FE-OPS-023 지표와 최근 등록 기업의 가입 상태를 보여 준다", async () => {
    renderPage();

    expect(await findStat("등록 기업")).toHaveTextContent("12개");
    expect(await findStat("담당자 가입 대기")).toHaveTextContent("4개");
    const table = await screen.findByRole("table", { name: "최근 등록 기업" });
    const rows = within(table).getAllByRole("row").slice(1);
    expect(rows[0]).toHaveTextContent("최근기업12026.12.17가입 완료");
    expect(rows[1]).toHaveTextContent("가입 대기");
    expect(rows[2]).toHaveTextContent("초대 필요");
  });

  it("UT-FE-OPS-024 기업이 없으면 지표는 0이고 빈 목록을 안내한다", async () => {
    responses = {
      [METRICS]: {
        totalCompanies: 0,
        pendingCompanies: 0,
        actionRequiredCompanies: 0,
      },
      [TRENDS]: trends(0, 0, 0, 0, 0, 0),
      [RECENT]: [],
      [COMPANIES]: inviteRequired(),
    };
    renderPage();

    expect(await findStat("등록 기업")).toHaveTextContent("0개");
    expect(
      await screen.findByText("등록된 기업이 없습니다."),
    ).toBeInTheDocument();
    expect(
      await screen.findByText("초대를 확인할 기업이 없습니다."),
    ).toBeInTheDocument();
  });

  it("UT-FE-OPS-025 월별 가입자 수와 전월 대비를 보여 준다", async () => {
    renderPage();

    const chart = await screen.findByRole("figure", {
      name: "최근 6개월 누적 가입자 수",
    });
    expect(
      within(chart)
        .getAllByRole("listitem")
        .map((item) => item.title),
    ).toEqual([
      "7월 0명",
      "8월 10명",
      "9월 20명",
      "10월 30명",
      "11월 40명",
      "12월 45명",
    ]);
    expect(screen.getByText("전월 대비 +5명")).toBeInTheDocument();
  });

  it("UT-FE-OPS-026 지난달 말일 가입자가 0명이면 전월 대비를 숨긴다", async () => {
    responses[TRENDS] = trends(0, 0, 0, 0, 0, 7);
    renderPage();

    await screen.findByRole("figure", { name: "최근 6개월 누적 가입자 수" });
    expect(screen.queryByText(/전월 대비/)).not.toBeInTheDocument();
  });

  it("UT-FE-OPS-027 초대 상태에 맞는 아이콘 이름과 발송 버튼을 보여 준다", async () => {
    renderPage();

    expect(
      await screen.findByRole("button", { name: "조치기업1 초대 보내기" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: "조치기업2 다시 보내기" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: "조치기업3 다시 보내기" }),
    ).toBeInTheDocument();
    for (const name of ["미발송", "발송 실패", "링크 만료"]) {
      expect(screen.getByRole("img", { name })).toHaveAttribute(
        "tabindex",
        "0",
      );
    }
    expect(client.get).toHaveBeenCalledWith(COMPANIES, {
      params: { status: "INVITE_REQUIRED", page: 0, size: 5 },
    });
  });

  it("UT-FE-OPS-028 초대를 보내면 안내하고 지표와 목록을 새로 받는다", async () => {
    client.post = vi.fn(async () => {
      responses[METRICS] = {
        totalCompanies: 12,
        pendingCompanies: 5,
        actionRequiredCompanies: 2,
      };
      responses[COMPANIES] = inviteRequired();
      return { data: { data: {} } };
    });
    renderPage();
    await userEvent
      .setup()
      .click(
        await screen.findByRole("button", { name: "조치기업1 초대 보내기" }),
      );

    expect(
      await screen.findByText("초대 메일이 발송되었습니다."),
    ).toBeInTheDocument();
    expect(client.post).toHaveBeenCalledWith("/ops/companies/1/invitation");
    await waitFor(() =>
      expect(screen.queryByText("조치기업1")).not.toBeInTheDocument(),
    );
    expect(await findStat("담당자 가입 대기")).toHaveTextContent("5개");
  });

  it("UT-FE-OPS-029 발송 실패와 재발송 제한을 구분해 안내한다", async () => {
    const user = userEvent.setup();
    client.post = vi
      .fn()
      .mockRejectedValueOnce(serverError("SERVICE_UNAVAILABLE", "서버 문구"))
      .mockRejectedValueOnce(
        serverError("RATE_LIMITED", "3분이 지나야 다시 보낼 수 있습니다."),
      );
    renderPage();
    const button = await screen.findByRole("button", {
      name: "조치기업2 다시 보내기",
    });

    await user.click(button);
    expect(
      await screen.findByText("초대 메일을 발송하지 못했습니다."),
    ).toBeInTheDocument();

    await user.click(button);
    expect(
      await screen.findByText("3분이 지나야 다시 보낼 수 있습니다."),
    ).toBeInTheDocument();
  });

  it("UT-FE-OPS-030 한 영역만 실패하면 나머지는 보여 주고 그 영역만 다시 시도한다", async () => {
    responses[TRENDS] = serverError("INTERNAL_ERROR", "서버 오류입니다.");
    renderPage();

    const retry = await screen.findByRole("button", { name: "다시 시도" });
    expect(await screen.findByText("최근기업1")).toBeInTheDocument();

    responses[TRENDS] = trends(1, 2, 3, 4, 5, 6);
    const metricCalls = () =>
      client.get.mock.calls.filter(([path]) => path === METRICS).length;
    const before = metricCalls();
    await userEvent.setup().click(retry);

    expect(await screen.findByText("전월 대비 +1명")).toBeInTheDocument();
    expect(metricCalls()).toBe(before);
  });

  it("UT-FE-OPS-031 전체보기를 누르면 기업 목록으로 간다", async () => {
    const user = userEvent.setup();
    renderPage();
    await user.click(await screen.findByRole("button", { name: "전체보기" }));
    expect(screen.getByText("기업 목록 화면")).toBeInTheDocument();
  });
});
