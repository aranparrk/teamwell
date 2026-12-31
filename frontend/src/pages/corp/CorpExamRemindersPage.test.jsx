import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getCorpExamAssignments } from "../../api/examAssignmentApi";
import {
  getCorpExamReminderHistory,
  retryCorpExamReminder,
  sendCorpExamReminders,
} from "../../api/corpExamReminderApi";
import CorpExamRemindersPage from "./CorpExamRemindersPage";

vi.mock("../../api/examAssignmentApi", () => ({
  getCorpExamAssignments: vi.fn(),
}));
vi.mock("../../api/corpExamReminderApi", () => ({
  getCorpExamReminderHistory: vi.fn(),
  retryCorpExamReminder: vi.fn(),
  sendCorpExamReminders: vi.fn(),
}));

beforeEach(() => {
  HTMLDialogElement.prototype.showModal = function showModal() {
    this.open = true;
  };
  HTMLDialogElement.prototype.close = function close() {
    this.open = false;
  };
  vi.mocked(getCorpExamAssignments).mockReset();
  vi.mocked(getCorpExamReminderHistory).mockReset();
  vi.mocked(retryCorpExamReminder).mockReset();
  vi.mocked(sendCorpExamReminders).mockReset();
  vi.mocked(getCorpExamAssignments).mockResolvedValue({
    items: [
      {
        assignmentId: 101,
        employeeName: "테스트직원일",
        employeeNo: "E0001",
        department: "개발팀",
        dueOn: "2026-12-31",
      },
    ],
    page: 0,
    size: 20,
    totalCount: 1,
    totalPages: 1,
  });
  vi.mocked(getCorpExamReminderHistory).mockResolvedValue({
    items: [
      {
        notificationId: 201,
        employeeName: "테스트직원일",
        employeeNo: "E0001",
        notificationType: "EXAM_REMINDER",
        title: "검진 안내(가짜)",
        deliveryStatus: "FAILED",
        failureReason: "전달 실패(가짜)",
        readAt: null,
        automatic: false,
        sentAt: "2026-12-30T03:00:00Z",
      },
    ],
    page: 0,
    size: 10,
    totalCount: 1,
    totalPages: 1,
  });
});

function renderPage() {
  return render(
    <MemoryRouter>
      <CorpExamRemindersPage />
    </MemoryRouter>,
  );
}

describe("기업 검진 독려 및 발송 이력", () => {
  it("UT-FE-CORP-028 미수검자와 발송 상태·실패 사유·열람 여부·발송 구분을 보여준다", async () => {
    renderPage();

    expect(await screen.findAllByText("테스트직원일")).toHaveLength(2);
    const history = screen.getByRole("region", { name: "검진 독려 발송 이력" });
    expect(within(history).getByText("발송 실패")).toBeInTheDocument();
    expect(within(history).getByText("검진 독려")).toBeInTheDocument();
    expect(within(history).getByText("검진 안내(가짜)")).toBeInTheDocument();
    expect(within(history).getByText("전달 실패(가짜)")).toBeInTheDocument();
    expect(within(history).getByText("미열람")).toBeInTheDocument();
    expect(within(history).getByText("수동")).toBeInTheDocument();
  });

  it("UT-FE-CORP-029 선택한 미수검자에게 알림을 보내고 결과를 안내한다", async () => {
    vi.mocked(sendCorpExamReminders).mockResolvedValue({
      requestedCount: 1,
      sentCount: 1,
      failedCount: 0,
    });
    renderPage();

    fireEvent.click(
      await screen.findByRole("checkbox", {
        name: "테스트직원일 독려 대상 선택",
      }),
    );
    fireEvent.click(
      screen.getByRole("button", { name: "선택한 1명에게 보내기" }),
    );

    expect(
      await screen.findByText("발송 완료 1건 · 발송 실패 0건"),
    ).toBeInTheDocument();
    await waitFor(() =>
      expect(sendCorpExamReminders).toHaveBeenCalledWith({
        notificationType: "EXAM_REMINDER",
        assignmentIds: [101],
        allNotExamined: false,
        message: undefined,
      }),
    );
    fireEvent.click(
      screen.getByRole("button", { name: "전체 미수검자에게 보내기" }),
    );
    expect(sendCorpExamReminders).toHaveBeenCalledTimes(1);
    expect(screen.getByText(/1명에게 검진 독려 알림/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "전체 발송" }));
    await waitFor(() =>
      expect(sendCorpExamReminders).toHaveBeenCalledWith({
        notificationType: "EXAM_REMINDER",
        assignmentIds: undefined,
        allNotExamined: true,
        message: undefined,
      }),
    );
  });

  it("UT-FE-CORP-035 재발송 실패 결과는 오류 안내로 표시한다", async () => {
    vi.mocked(retryCorpExamReminder).mockResolvedValue({
      deliveryStatus: "FAILED",
    });
    renderPage();

    fireEvent.click(await screen.findByRole("button", { name: "다시 보내기" }));
    expect(screen.getByText(/최근 발송이 실패했습니다/)).toBeInTheDocument();
    fireEvent.click(
      within(screen.getByRole("dialog")).getByRole("button", {
        name: "다시 보내기",
      }),
    );

    await waitFor(() =>
      expect(retryCorpExamReminder).toHaveBeenCalledWith(201),
    );
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "재발송에 실패했습니다.",
    );
  });
});
