import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
} from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, useLocation } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  getNotifications,
  markNotificationRead,
} from "../../api/notificationApi";
import { connectNotifications } from "../../api/notificationSocket";
import NotificationBell from "./NotificationBell";

// 서버를 부르지 않고 알림 API 결과를 직접 정한다.
vi.mock("../../api/notificationApi", () => ({
  getNotifications: vi.fn(),
  markNotificationRead: vi.fn(),
}));
vi.mock("../../api/notificationSocket", () => ({
  connectNotifications: vi.fn(() => () => {}),
}));

const REJECTED = {
  notificationId: 11,
  type: "EXAM_REJECTED",
  title: "결과지 반려(가짜)",
  body: "반려 사유(가짜)",
  senderName: "가짜담당자",
  senderDepartment: "가짜부서",
  sentAt: "2026-12-30T01:00:00Z",
  readAt: null,
  examAssignmentId: 7,
  followUpCaseId: null,
};
const GUIDANCE = {
  notificationId: 10,
  type: "FOLLOW_UP_GUIDANCE",
  title: "사후관리 안내(가짜)",
  body: "안내 본문(가짜)",
  senderName: "가짜담당자",
  senderDepartment: null,
  sentAt: "2026-12-29T01:00:00Z",
  readAt: "2026-12-29T02:00:00Z",
  examAssignmentId: null,
  followUpCaseId: 3,
};

let unreadCount;
let pages;

function CurrentPath() {
  return <p>현재 주소 {useLocation().pathname}</p>;
}

function renderBell() {
  render(
    <MemoryRouter initialEntries={["/corp"]}>
      <NotificationBell />
      <CurrentPath />
    </MemoryRouter>,
  );
}

describe("NotificationBell", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    unreadCount = 1;
    pages = [[REJECTED, GUIDANCE]];
    getNotifications.mockImplementation(async ({ unreadOnly, page = 0 }) =>
      unreadOnly
        ? { items: [], totalCount: unreadCount, totalPages: 1 }
        : { items: pages[page], totalCount: 2, totalPages: pages.length },
    );
    markNotificationRead.mockImplementation(async () => {
      unreadCount = 0;
      return {};
    });
  });

  it("UT-FE-COMMON-021 안 읽은 알림이 있으면 종에 표시하고 누르면 알림 목록을 보여 준다", async () => {
    renderBell();

    await userEvent.click(
      await screen.findByRole("button", { name: "알림, 안 읽음 1개" }),
    );

    expect(await screen.findByText("반려 사유(가짜)")).toBeInTheDocument();
    expect(screen.getByText("사후관리 안내(가짜)")).toBeInTheDocument();
    expect(screen.getByText(/2026-12-30 10:00/)).toBeInTheDocument();
    expect(screen.getAllByText("안 읽음")).toHaveLength(1);
  });

  it("UT-FE-COMMON-035 알림마다 보낸 담당자의 부서와 이름을 보여 주고 자동으로 보낸 알림은 자동 알림으로 보여 준다", async () => {
    const automatic = {
      ...REJECTED,
      notificationId: 9,
      senderName: null,
      senderDepartment: null,
    };
    pages = [[REJECTED, GUIDANCE, automatic]];
    renderBell();

    await userEvent.click(
      await screen.findByRole("button", { name: "알림, 안 읽음 1개" }),
    );

    expect(
      await screen.findByText("가짜부서 가짜담당자 · 2026-12-30 10:00"),
    ).toBeInTheDocument();
    expect(
      screen.getByText("가짜담당자 · 2026-12-29 10:00"),
    ).toBeInTheDocument();
    expect(
      screen.getByText("자동 알림 · 2026-12-30 10:00"),
    ).toBeInTheDocument();
  });

  it("UT-FE-COMMON-022 알림을 누르면 읽음 처리하고 해당 화면으로 가며 종의 표시가 사라진다", async () => {
    renderBell();
    await userEvent.click(
      await screen.findByRole("button", { name: "알림, 안 읽음 1개" }),
    );

    await userEvent.click(await screen.findByText("결과지 반려(가짜)"));

    expect(markNotificationRead).toHaveBeenCalledWith(11);
    expect(
      screen.getByText("현재 주소 /me/exams/7/submissions"),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole("region", { name: "내 알림" }),
    ).not.toBeInTheDocument();
    expect(
      await screen.findByRole("button", { name: "알림" }),
    ).toBeInTheDocument();
  });

  it("UT-FE-COMMON-023 읽음 처리에 실패해도 해당 화면으로 가고 안 읽음으로 남는다", async () => {
    const consoleError = vi
      .spyOn(console, "error")
      .mockImplementation(() => {});
    markNotificationRead.mockRejectedValue(new Error("예시 실패"));
    renderBell();
    await userEvent.click(
      await screen.findByRole("button", { name: "알림, 안 읽음 1개" }),
    );

    await userEvent.click(await screen.findByText("결과지 반려(가짜)"));

    expect(
      screen.getByText("현재 주소 /me/exams/7/submissions"),
    ).toBeInTheDocument();
    await waitFor(() => expect(consoleError).toHaveBeenCalled());
    expect(
      screen.getByRole("button", { name: "알림, 안 읽음 1개" }),
    ).toBeInTheDocument();
    consoleError.mockRestore();
  });

  it("UT-FE-COMMON-024 더 보기를 누르면 다음 알림을 이어 붙이고 같은 알림은 한 번만 보여 준다", async () => {
    pages = [[REJECTED], [REJECTED, GUIDANCE]];
    renderBell();
    await userEvent.click(await screen.findByRole("button", { name: /알림/ }));

    await userEvent.click(
      await screen.findByRole("button", { name: "더 보기" }),
    );

    expect(await screen.findByText("사후관리 안내(가짜)")).toBeInTheDocument();
    expect(screen.getAllByText("결과지 반려(가짜)")).toHaveLength(1);
    expect(
      screen.queryByRole("button", { name: "더 보기" }),
    ).not.toBeInTheDocument();
  });

  it("UT-FE-COMMON-025 조회에 실패하면 이유와 다시 시도를, 알림이 없으면 없다고 보여 준다", async () => {
    unreadCount = 0;
    pages = [[]];
    renderBell();
    getNotifications.mockRejectedValueOnce({
      response: { data: { error: { message: "예시 오류 문구" } } },
    });
    await userEvent.click(screen.getByRole("button", { name: "알림" }));
    expect(await screen.findByText("예시 오류 문구")).toBeInTheDocument();

    await userEvent.click(screen.getByRole("button", { name: "다시 시도" }));

    expect(await screen.findByText("받은 알림이 없어요.")).toBeInTheDocument();
  });

  it("UT-FE-COMMON-026 Esc를 누르거나 바깥을 누르면 목록을 닫는다", async () => {
    renderBell();
    const bell = await screen.findByRole("button", {
      name: "알림, 안 읽음 1개",
    });
    await userEvent.click(bell);
    expect(screen.getByRole("region", { name: "내 알림" })).toBeInTheDocument();

    await userEvent.keyboard("{Escape}");
    expect(
      screen.queryByRole("region", { name: "내 알림" }),
    ).not.toBeInTheDocument();
    expect(bell).toHaveFocus();

    await userEvent.click(bell);
    await userEvent.click(screen.getByText("현재 주소 /corp"));
    expect(
      screen.queryByRole("region", { name: "내 알림" }),
    ).not.toBeInTheDocument();
  });

  it("UT-FE-COMMON-031 실시간으로 새 알림이 오면 화면을 옮기지 않아도 종과 펼친 목록에 바로 보여 준다", async () => {
    unreadCount = 0;
    pages = [[GUIDANCE]];
    renderBell();
    await userEvent.click(screen.getByRole("button", { name: "알림" }));
    await screen.findByText("사후관리 안내(가짜)");

    unreadCount = 1;
    pages = [[REJECTED, GUIDANCE]];
    act(() => connectNotifications.mock.calls[0][0].onNotification(REJECTED));

    expect(
      await screen.findByRole("button", { name: "알림, 안 읽음 1개" }),
    ).toBeInTheDocument();
    expect(await screen.findByText("결과지 반려(가짜)")).toBeInTheDocument();
    expect(screen.getAllByText("사후관리 안내(가짜)")).toHaveLength(1);
  });

  it("UT-FE-COMMON-032 목록이 접혀 있을 때 새 알림이 오면 제목만 팝업으로 보여 주고, 누르면 읽음 처리하고 해당 화면으로 간다", async () => {
    renderBell();
    act(() => connectNotifications.mock.calls[0][0].onNotification(REJECTED));

    const title = await screen.findByText("결과지 반려(가짜)");
    expect(screen.queryByText("반려 사유(가짜)")).not.toBeInTheDocument();

    await userEvent.click(title);
    expect(markNotificationRead).toHaveBeenCalledWith(11);
    expect(
      screen.getByText("현재 주소 /me/exams/7/submissions"),
    ).toBeInTheDocument();
    expect(screen.queryByText("새 알림")).not.toBeInTheDocument();
  });

  it("UT-FE-COMMON-033 새 알림 팝업은 닫기를 누르거나 6초가 지나면 서서히 사라지고 안 읽음으로 남는다", async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    try {
      renderBell();
      const { onNotification } = connectNotifications.mock.calls[0][0];

      act(() => onNotification(REJECTED));
      await screen.findByText("새 알림");
      act(() => vi.advanceTimersByTime(6000));
      act(() => vi.advanceTimersByTime(400));
      expect(screen.queryByText("새 알림")).not.toBeInTheDocument();

      act(() => onNotification(REJECTED));
      fireEvent.click(
        await screen.findByRole("button", { name: "새 알림 닫기" }),
      );
      act(() => vi.advanceTimersByTime(400));
      expect(screen.queryByText("새 알림")).not.toBeInTheDocument();
      expect(markNotificationRead).not.toHaveBeenCalled();
    } finally {
      vi.useRealTimers();
    }
  });

  it("UT-FE-COMMON-034 종에 안 읽은 알림 수를 숫자로 보여 주고 100개부터는 99+로 보여 준다", async () => {
    unreadCount = 99;
    renderBell();
    expect(await screen.findByText("99")).toBeInTheDocument();

    unreadCount = 100;
    act(() => connectNotifications.mock.calls[0][0].onNotification(REJECTED));
    expect(await screen.findByText("99+")).toBeInTheDocument();
  });
});
