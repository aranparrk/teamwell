import { fireEvent, render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { beforeAll, beforeEach, describe, expect, it, vi } from "vitest";
import {
  getExamAssignments,
  reportExamDate,
} from "../../api/examAssignmentApi";
import { getMyDashboard } from "../../api/myDashboardApi";
import { getMyExamResults } from "../../api/myExamResultApi";
import MyHealthHomePage from "./MyHealthHomePage";
import { getTodayString } from "./examScheduleUtils";

vi.mock("../../api/examAssignmentApi", () => ({
  getExamAssignments: vi.fn(),
  reportExamDate: vi.fn(),
}));
vi.mock("../../api/myDashboardApi", () => ({ getMyDashboard: vi.fn() }));
vi.mock("../../api/myExamResultApi", () => ({ getMyExamResults: vi.fn() }));
vi.mock("../../routes/usePageBreadcrumbs", () => ({
  usePageBreadcrumbs: (title) => [{ label: "TeamWell" }, { label: title }],
}));

const NOT_EXAMINED = {
  assignmentId: 12,
  examYear: 2026,
  examType: "REGULAR",
  roundNo: 1,
  scheduledOn: "2026-12-28",
  dueOn: "2026-12-31",
  reportedExamOn: null,
  attendanceStatus: "NOT_EXAMINED",
  completedAt: null,
};
const PENDING = {
  ...NOT_EXAMINED,
  reportedExamOn: "2026-12-15",
  attendanceStatus: "PENDING_CONFIRMATION",
};
const DASHBOARD = {
  currentExam: null,
  followUp: { activeCaseCount: 0, checklistTotal: 0, checklistCompleted: 0 },
  nextConsultation: null,
  unreadNotificationCount: 0,
};
const REPORT_BUTTON = "2026년 정기검진 검진일 신고";
const EDIT_BUTTON = "2026년 정기검진 검진일 수정";

function renderPage() {
  render(
    <MemoryRouter>
      <MyHealthHomePage />
    </MemoryRouter>,
  );
}

function serverError(status, code, message) {
  return { response: { status, data: { error: { code, message } } } };
}

async function openReport(buttonName = REPORT_BUTTON) {
  await userEvent.click(
    await screen.findByRole("button", { name: buttonName }),
  );
  return within(screen.getByRole("dialog"));
}

function enterDate(dialog, value) {
  fireEvent.change(dialog.getByLabelText(/검진받은 날짜/), {
    target: { value },
  });
}

describe("검진일 신고", () => {
  // jsdom은 <dialog>의 열기·닫기 함수를 지원하지 않아 테스트에서만 채운다.
  beforeAll(() => {
    HTMLDialogElement.prototype.showModal = function showModal() {
      this.open = true;
    };
    HTMLDialogElement.prototype.close = function close() {
      this.open = false;
    };
  });

  beforeEach(() => {
    vi.mocked(getExamAssignments)
      .mockReset()
      .mockResolvedValue({ items: [NOT_EXAMINED] });
    vi.mocked(reportExamDate).mockReset();
    vi.mocked(getMyExamResults)
      .mockReset()
      .mockResolvedValue({ items: [], totalPages: 0 });
    vi.mocked(getMyDashboard).mockReset().mockResolvedValue(DASHBOARD);
  });

  it("UT-FE-EMP-051 신고하면 알리고 일정과 요약을 다시 불러와 확인 대기로 보여 준다", async () => {
    vi.mocked(getMyDashboard)
      .mockResolvedValueOnce({ ...DASHBOARD, currentExam: NOT_EXAMINED })
      .mockResolvedValueOnce({ ...DASHBOARD, currentExam: PENDING });
    vi.mocked(getExamAssignments)
      .mockResolvedValueOnce({ items: [NOT_EXAMINED] })
      .mockResolvedValueOnce({ items: [PENDING] });
    vi.mocked(reportExamDate).mockResolvedValue({});
    renderPage();
    const summaryName = { name: "내 건강 요약" };
    expect(await screen.findByRole("region", summaryName)).toHaveTextContent(
      "미수검",
    );
    const dialog = await openReport();

    enterDate(dialog, "2026-12-15");
    await userEvent.click(dialog.getByRole("button", { name: "신고하기" }));

    // 요약 카드, 배너, 일정 표가 모두 바뀌어야 한다.
    expect(
      await screen.findByRole("heading", { name: /^검진일을 신고했어요/ }),
    ).toBeInTheDocument();
    expect(await screen.findByRole("region", summaryName)).toHaveTextContent(
      "수검 확인 대기",
    );
    expect(screen.getByRole("table")).toHaveTextContent("수검 확인 대기");
    expect(reportExamDate).toHaveBeenCalledWith(12, "2026-12-15");
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    expect(screen.getByRole("status")).toHaveTextContent(
      "검진일을 신고했어요.",
    );
    expect(getMyDashboard).toHaveBeenCalledTimes(2);
  });

  it("UT-FE-EMP-052 날짜가 비었거나 내일이면 안내하고 서버에 보내지 않는다", async () => {
    renderPage();
    const dialog = await openReport();
    const submit = dialog.getByRole("button", { name: "신고하기" });

    await userEvent.click(submit);
    expect(dialog.getByRole("alert")).toHaveTextContent(
      "검진일을 입력해 주세요.",
    );

    const now = new Date();
    enterDate(
      dialog,
      getTodayString(
        new Date(now.getFullYear(), now.getMonth(), now.getDate() + 1),
      ),
    );
    await userEvent.click(submit);
    expect(dialog.getByRole("alert")).toHaveTextContent(
      "검진일은 오늘이나 지난 날짜로 입력해 주세요.",
    );
    expect(reportExamDate).not.toHaveBeenCalled();
  });

  it("UT-FE-EMP-053 확인 대기 중이면 신고한 날짜를 채워 두고 고칠 수 있다", async () => {
    vi.mocked(getExamAssignments).mockResolvedValue({ items: [PENDING] });
    vi.mocked(reportExamDate).mockResolvedValue({});
    renderPage();

    expect(
      await screen.findByRole("heading", { name: /^검진일을 신고했어요/ }),
    ).toBeInTheDocument();
    const dialog = await openReport(EDIT_BUTTON);
    expect(dialog.getByLabelText(/검진받은 날짜/)).toHaveValue("2026-12-15");

    enterDate(dialog, "2026-12-14");
    await userEvent.click(dialog.getByRole("button", { name: "수정하기" }));

    expect(reportExamDate).toHaveBeenCalledWith(12, "2026-12-14");
  });

  it("UT-FE-EMP-054 그사이 확정된 일정(409)이면 이유를 알리고 일정을 다시 불러온다", async () => {
    vi.mocked(reportExamDate).mockRejectedValue(
      serverError(409, "INVALID_STATE", "이미 수검 완료된 일정입니다."),
    );
    renderPage();
    const dialog = await openReport();

    enterDate(dialog, "2026-12-15");
    await userEvent.click(dialog.getByRole("button", { name: "신고하기" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "이미 수검 완료된 일정입니다.",
    );
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    expect(getExamAssignments).toHaveBeenCalledTimes(2);
  });

  it("UT-FE-EMP-055 신고에 실패하면 창과 입력한 날짜를 그대로 두고 오류를 알린다", async () => {
    vi.mocked(reportExamDate).mockRejectedValue(new Error("network"));
    renderPage();
    const dialog = await openReport();

    enterDate(dialog, "2026-12-15");
    await userEvent.click(dialog.getByRole("button", { name: "신고하기" }));

    expect(await dialog.findByRole("alert")).toHaveTextContent(
      "요청을 처리하지 못했어요.",
    );
    expect(dialog.getByLabelText(/검진받은 날짜/)).toHaveValue("2026-12-15");
    expect(dialog.getByRole("button", { name: "신고하기" })).toBeEnabled();
    expect(getExamAssignments).toHaveBeenCalledTimes(1);
  });

  it.each(["COMPLETED", "EXCLUDED"])(
    "UT-FE-EMP-056 완료되었거나 제외된 일정에는 신고 버튼이 없다: %s",
    async (attendanceStatus) => {
      vi.mocked(getExamAssignments).mockResolvedValue({
        items: [{ ...NOT_EXAMINED, attendanceStatus }],
      });
      renderPage();

      expect(
        await screen.findByRole("button", {
          name: "2026년 정기검진 결과지 제출",
        }),
      ).toBeInTheDocument();
      expect(
        screen.queryByRole("button", { name: /검진일 (신고|수정)/ }),
      ).not.toBeInTheDocument();
    },
  );
});
