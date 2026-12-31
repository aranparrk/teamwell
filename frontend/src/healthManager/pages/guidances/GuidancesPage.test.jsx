import {
  cleanup,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes, useLocation } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  getFollowUpGuidance,
  getFollowUpGuidances,
  retryNotificationDelivery,
} from "../../../api/followUpGuidanceApi";
import GuidancesPage from "./GuidancesPage";

// 서버를 부르지 않고 API 결과를 직접 정한다.
vi.mock("../../../api/followUpGuidanceApi", () => ({
  getFollowUpGuidances: vi.fn(),
  getFollowUpGuidance: vi.fn(),
  retryNotificationDelivery: vi.fn(),
}));

// jsdom에는 <dialog>의 showModal이 없어서 열림만 흉내 낸다.
beforeEach(() => {
  HTMLDialogElement.prototype.showModal = vi.fn(function showModal() {
    this.setAttribute("open", "");
  });
  HTMLDialogElement.prototype.close = vi.fn(function close() {
    this.removeAttribute("open");
  });
  vi.mocked(getFollowUpGuidances).mockReset();
  vi.mocked(getFollowUpGuidance).mockReset();
  vi.mocked(retryNotificationDelivery).mockReset();
  vi.mocked(getFollowUpGuidances).mockResolvedValue(
    guidancePage([sentRow(), failedRow()]),
  );
  vi.mocked(getFollowUpGuidance).mockResolvedValue(guidanceDetail());
});

// 재안내가 넘기는 안내문 번호를 확인하기 위한 가짜 검토 화면
function ReviewStub() {
  return <p>검토 화면 {useLocation().state?.draftId}</p>;
}

const renderPage = (entry = "/health/guidance") =>
  render(
    <MemoryRouter initialEntries={[entry]}>
      <Routes>
        <Route path="/health/guidance" element={<GuidancesPage />} />
        <Route path="/health/ai-reviews" element={<ReviewStub />} />
      </Routes>
    </MemoryRouter>,
  );

const sentRow = (overrides = {}) => ({
  notificationId: 1101,
  caseId: 901,
  caseStatus: "IN_PROGRESS",
  employeeName: "테스트직원일",
  title: "건강검진 사후관리 안내",
  deliveryStatus: "SENT",
  sentAt: "2026-12-17T05:30:00Z",
  readAt: null,
  ...overrides,
});

const failedRow = (overrides = {}) => ({
  notificationId: 1102,
  caseId: 902,
  caseStatus: "IN_PROGRESS",
  employeeName: "테스트직원이",
  title: "건강검진 사후관리 안내",
  deliveryStatus: "FAILED",
  sentAt: null,
  readAt: null,
  ...overrides,
});

const guidancePage = (items, counts) => ({
  counts: counts ?? { sent: 1, read: 0, unread: 1, readRate: 0 },
  items,
  page: 0,
  size: 10,
  totalCount: items.length,
  totalPages: items.length ? 1 : 0,
});

const guidanceDetail = (overrides = {}) => ({
  notificationId: 1102,
  caseId: 902,
  caseStatus: "IN_PROGRESS",
  employeeName: "테스트직원이",
  title: "건강검진 사후관리 안내",
  body: "테스트직원이님, 안내문 본문(가짜)",
  createdByName: "테스트보건담당",
  deliveries: [
    {
      deliveryStatus: "FAILED",
      failureReason: "발송 실패(테스트)",
      attemptedAt: "2026-12-17T05:30:00Z",
    },
  ],
  readAt: null,
  ...overrides,
});

const retryResult = (overrides = {}) => ({
  deliveryStatus: "SENT",
  caseStatus: "IN_PROGRESS",
  additionalExam: null,
  ...overrides,
});

const serverError = (status, code, message) => ({
  response: { status, data: { error: { code, message } } },
});

// 목록 표에도 같은 글자가 있어서, 창 안에서만 찾는다.
const retryDialog = () =>
  screen.findByRole("dialog", { name: "안내 다시 보내기" });

describe("안내 발송 결과 목록", () => {
  it("UT-FE-HEALTH-092 실패한 안내도 발송 실패로 목록에 보여 주고, 건수와 확인율은 서버가 센 성공 건만 보여 준다", async () => {
    vi.mocked(getFollowUpGuidances).mockResolvedValue(
      guidancePage([sentRow({ readAt: "2026-12-18T01:00:00Z" }), failedRow()], {
        sent: 4,
        read: 3,
        unread: 1,
        readRate: 0.75,
      }),
    );

    renderPage();

    const table = await screen.findByRole("region", { name: "안내 발송 이력" });
    expect(within(table).getByText("테스트직원일")).toBeInTheDocument();
    expect(within(table).getByText("발송 성공")).toBeInTheDocument();
    expect(within(table).getByText("테스트직원이")).toBeInTheDocument();
    expect(within(table).getByText("발송 실패")).toBeInTheDocument();
    // 열람 여부는 발송에 성공한 안내에만 말하고, 실패한 안내는 -로 둔다.
    const sentRowCells = within(
      screen.getByRole("row", { name: /테스트직원일/ }),
    );
    expect(sentRowCells.getByText("열람")).toBeInTheDocument();
    expect(
      within(screen.getByRole("row", { name: /테스트직원이/ })).queryByText(
        /열람/,
      ),
    ).toBeNull();
    expect(screen.getByText("75")).toBeInTheDocument();
    expect(screen.getByText("확인율")).toBeInTheDocument();
    expect(getFollowUpGuidances).toHaveBeenCalledWith({
      from: "",
      to: "",
      readStatus: "",
      deliveryStatus: "",
      unreadOver7Days: undefined,
      keyword: "",
      page: 0,
      size: 10,
    });
  });

  it("UT-FE-HEALTH-093 발송에 성공한 건이 없으면 확인율을 -로 보여 준다", async () => {
    vi.mocked(getFollowUpGuidances).mockResolvedValue(
      guidancePage([failedRow()], {
        sent: 0,
        read: 0,
        unread: 0,
        readRate: null,
      }),
    );

    renderPage();

    await screen.findByText("테스트직원이");
    expect(screen.getByText("확인율").parentElement).toHaveTextContent("-");
  });

  it("UT-FE-HEALTH-094 안내가 없으면 빈 목록 안내를, 못 불러오면 서버 문구와 다시 시도 버튼을 보여 준다", async () => {
    vi.mocked(getFollowUpGuidances).mockResolvedValueOnce(guidancePage([]));
    const { unmount } = renderPage();
    expect(
      await screen.findByText("조건에 맞는 안내가 없어요."),
    ).toBeInTheDocument();
    unmount();

    vi.mocked(getFollowUpGuidances).mockRejectedValueOnce(
      serverError(403, "FORBIDDEN", "접근 권한이 없습니다."),
    );
    const user = userEvent.setup();
    renderPage();
    expect(
      await screen.findByText("접근 권한이 없습니다."),
    ).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "다시 시도" }));
    expect(await screen.findByText("테스트직원일")).toBeInTheDocument();
  });

  it("UT-FE-HEALTH-095 열람·발송 상태, 7일 미열람, 기간, 검색어를 고르면 그 조건으로 다시 받는다", async () => {
    const user = userEvent.setup();
    renderPage();
    await screen.findByText("테스트직원일");

    await user.selectOptions(
      screen.getByRole("combobox", { name: "열람 상태" }),
      "UNREAD",
    );
    await user.selectOptions(
      screen.getByRole("combobox", { name: "발송 상태" }),
      "FAILED",
    );
    await user.click(
      screen.getByRole("checkbox", {
        name: "안내 후 7일이 지나도 열지 않은 건만 보기",
      }),
    );
    fireEvent.change(screen.getByLabelText("시작일"), {
      target: { value: "2026-12-01" },
    });
    fireEvent.change(screen.getByLabelText("종료일"), {
      target: { value: "2026-12-31" },
    });
    await user.type(
      screen.getByRole("searchbox", { name: "이름 또는 사번 검색" }),
      "테스트",
    );

    await waitFor(() =>
      expect(getFollowUpGuidances).toHaveBeenLastCalledWith({
        from: "2026-12-01",
        to: "2026-12-31",
        readStatus: "UNREAD",
        deliveryStatus: "FAILED",
        unreadOver7Days: true,
        keyword: "테스트",
        page: 0,
        size: 10,
      }),
    );
  });

  it("UT-FE-HEALTH-096 시작일이 종료일보다 늦으면 서버를 부르지 않고 기간 오류를 보여 준다", async () => {
    renderPage();
    await screen.findByText("테스트직원일");

    // 종료일만 고른 상태는 올바른 기간이라 서버를 부른다. 그 뒤 시작일을 늦게 고르면 부르지 않아야 한다.
    fireEvent.change(screen.getByLabelText("종료일"), {
      target: { value: "2026-12-01" },
    });
    await waitFor(() =>
      expect(getFollowUpGuidances).toHaveBeenLastCalledWith(
        expect.objectContaining({ to: "2026-12-01" }),
      ),
    );
    vi.mocked(getFollowUpGuidances).mockClear();
    fireEvent.change(screen.getByLabelText("시작일"), {
      target: { value: "2026-12-31" },
    });

    expect(
      await screen.findByText("시작일은 종료일보다 늦을 수 없어요."),
    ).toBeInTheDocument();
    expect(getFollowUpGuidances).not.toHaveBeenCalled();
  });
});

describe("실패한 안내 다시 보내기", () => {
  it("UT-FE-HEALTH-097 관리 중 건의 실패한 안내는 병원 검사를 묻지 않고 다시 보내 성공하면 알리고 목록을 다시 받는다", async () => {
    vi.mocked(retryNotificationDelivery).mockResolvedValue(retryResult());
    const user = userEvent.setup();
    renderPage();
    await screen.findByText("테스트직원이");

    await user.click(
      screen.getByRole("button", { name: "테스트직원이님 안내 다시 보내기" }),
    );
    const dialog = within(await retryDialog());
    expect(dialog.queryByRole("radio")).toBeNull();
    await user.click(dialog.getByRole("button", { name: "다시 보내기" }));

    expect(retryNotificationDelivery).toHaveBeenCalledWith(1102, undefined);
    expect(
      await screen.findByText("안내를 다시 보냈어요."),
    ).toBeInTheDocument();
    expect(getFollowUpGuidances).toHaveBeenCalledTimes(2);
    expect(
      screen.queryByRole("dialog", { name: "안내 다시 보내기" }),
    ).toBeNull();
  });

  it("UT-FE-HEALTH-098 안내 전 건의 처음 안내는 병원 검사 여부를 골라야 보낼 수 있고 고른 값을 보내며 기한을 알린다", async () => {
    vi.mocked(getFollowUpGuidances).mockResolvedValue(
      guidancePage([failedRow({ caseStatus: "PENDING" })]),
    );
    vi.mocked(retryNotificationDelivery).mockResolvedValue(
      retryResult({
        additionalExam: {
          assignmentId: 302,
          roundNo: 1,
          dueOn: "2027-01-18",
        },
      }),
    );
    const user = userEvent.setup();
    renderPage();

    await user.click(
      await screen.findByRole("button", {
        name: "테스트직원이님 안내 다시 보내기",
      }),
    );
    const dialog = within(await retryDialog());
    const send = dialog.getByRole("button", { name: "다시 보내기" });
    expect(send).toBeDisabled();
    await user.click(
      dialog.getByRole("radio", { name: "병원 검사가 필요해요" }),
    );
    expect(send).toBeEnabled();
    await user.click(send);

    expect(retryNotificationDelivery).toHaveBeenCalledWith(1102, {
      needsAdditionalExam: true,
    });
    expect(
      await screen.findByText(
        "안내를 다시 보냈어요. 병원 검사 결과지 제출 기한은 2027.01.18이에요.",
      ),
    ).toBeInTheDocument();
  });

  it("UT-FE-HEALTH-099 완료·취소된 건의 실패한 안내는 다시 보내기 버튼이 꺼져 있고 성공한 안내에는 다시 보내기 버튼이 없다", async () => {
    vi.mocked(getFollowUpGuidances).mockResolvedValue(
      guidancePage([
        sentRow(),
        failedRow({ caseStatus: "COMPLETED" }),
        failedRow({
          notificationId: 1103,
          employeeName: "테스트직원삼",
          caseStatus: "CANCELED",
        }),
      ]),
    );

    renderPage();

    await screen.findByText("테스트직원이");
    expect(
      screen.getByRole("button", { name: "테스트직원이님 안내 다시 보내기" }),
    ).toBeDisabled();
    expect(
      screen.getByRole("button", { name: "테스트직원삼님 안내 다시 보내기" }),
    ).toBeDisabled();
    expect(
      screen.queryByRole("button", { name: "테스트직원일님 안내 다시 보내기" }),
    ).toBeNull();
  });

  it("UT-FE-HEALTH-100 다시 보내도 실패하면 성공처럼 보이지 않게 오류를 보여 주고 창을 닫지 않고 목록을 다시 받는다", async () => {
    vi.mocked(retryNotificationDelivery).mockResolvedValue(
      retryResult({ deliveryStatus: "FAILED" }),
    );
    const user = userEvent.setup();
    renderPage();
    await user.click(
      await screen.findByRole("button", {
        name: "테스트직원이님 안내 다시 보내기",
      }),
    );

    await user.click(
      within(await retryDialog()).getByRole("button", { name: "다시 보내기" }),
    );

    expect(
      await screen.findByText(/이번에도 직원에게 전달되지 못했어요/),
    ).toBeInTheDocument();
    expect(screen.queryByText("안내를 다시 보냈어요.")).toBeNull();
    expect(
      screen.getByRole("dialog", { name: "안내 다시 보내기" }),
    ).toBeInTheDocument();
    expect(getFollowUpGuidances).toHaveBeenCalledTimes(2);
  });

  it("UT-FE-HEALTH-101 이미 보낸 안내(409)면 서버 문구를 보여 주고 오래된 목록을 다시 받으며, 응답을 기다리는 동안 버튼을 막는다", async () => {
    let rejectRetry;
    vi.mocked(retryNotificationDelivery).mockReturnValue(
      new Promise((_, reject) => {
        rejectRetry = reject;
      }),
    );
    const user = userEvent.setup();
    renderPage();
    await user.click(
      await screen.findByRole("button", {
        name: "테스트직원이님 안내 다시 보내기",
      }),
    );
    const dialog = within(await retryDialog());
    const send = dialog.getByRole("button", { name: "다시 보내기" });

    await user.click(send);
    expect(send).toBeDisabled();
    rejectRetry(
      serverError(
        409,
        "INVALID_STATE",
        "이미 보낸 알림입니다. 화면을 새로 고쳐 주세요.",
      ),
    );

    expect(
      await screen.findByText("이미 보낸 알림입니다. 화면을 새로 고쳐 주세요."),
    ).toBeInTheDocument();
    expect(retryNotificationDelivery).toHaveBeenCalledTimes(1);
    await waitFor(() => expect(getFollowUpGuidances).toHaveBeenCalledTimes(2));
    expect(send).toBeEnabled();
  });
});

describe("안내 발송 상세 창", () => {
  it("UT-FE-HEALTH-102 이름을 누르면 상세를 한 번만 불러와 본문·발송 시도·열람 기록 안내를 보여 주고 확인 완료는 바뀌지 않는다고 알린다", async () => {
    vi.mocked(getFollowUpGuidance).mockResolvedValue(
      guidanceDetail({
        deliveries: [
          {
            deliveryStatus: "FAILED",
            failureReason: "발송 실패(테스트)",
            attemptedAt: "2026-12-17T05:30:00Z",
          },
          {
            deliveryStatus: "SENT",
            failureReason: null,
            attemptedAt: "2026-12-17T06:30:00Z",
          },
        ],
      }),
    );
    const user = userEvent.setup();
    renderPage();

    await user.click(
      await screen.findByRole("button", { name: "테스트직원이" }),
    );

    const panel = within(
      await screen.findByRole("dialog", { name: "안내 발송 상세" }),
    );
    expect(
      await panel.findByText("테스트직원이님, 안내문 본문(가짜)"),
    ).toBeInTheDocument();
    expect(getFollowUpGuidance).toHaveBeenCalledTimes(1);
    expect(getFollowUpGuidance).toHaveBeenCalledWith(1102);
    expect(panel.getByText(/열람 기록이 남아요/)).toBeInTheDocument();
    expect(panel.getByText(/확인 완료.*바뀌지 않아요/)).toBeInTheDocument();
    expect(panel.getByText("실패 이유: 발송 실패(테스트)")).toBeInTheDocument();
    expect(panel.getAllByText(/^발송 (성공|실패)$/)).toHaveLength(2);
    expect(panel.getByText(/아직 열지 않았어요/)).toBeInTheDocument();
    // 이미 성공한 안내라 다시 보내기 버튼이 없다.
    expect(panel.queryByRole("button", { name: "다시 보내기" })).toBeNull();
  });

  it("UT-FE-HEALTH-103 상세를 못 불러오면 서버 문구만 보여 주고 본문은 보여 주지 않는다", async () => {
    vi.mocked(getFollowUpGuidance).mockRejectedValue(
      serverError(500, "INTERNAL_ERROR", "잠시 후 다시 시도해 주세요."),
    );
    const user = userEvent.setup();
    renderPage();

    await user.click(
      await screen.findByRole("button", { name: "테스트직원이" }),
    );

    expect(
      await screen.findByText("잠시 후 다시 시도해 주세요."),
    ).toBeInTheDocument();
    expect(screen.queryByText("테스트직원이님, 안내문 본문(가짜)")).toBeNull();
  });

  it("UT-FE-HEALTH-104 상세 창에서 실패한 안내를 다시 보내 성공하면 상세 창을 닫고 목록을 다시 받는다", async () => {
    vi.mocked(retryNotificationDelivery).mockResolvedValue(retryResult());
    const user = userEvent.setup();
    renderPage();
    await user.click(
      await screen.findByRole("button", { name: "테스트직원이" }),
    );
    const panel = within(
      await screen.findByRole("dialog", { name: "안내 발송 상세" }),
    );

    await user.click(await panel.findByRole("button", { name: "다시 보내기" }));
    await user.click(
      within(await retryDialog()).getByRole("button", { name: "다시 보내기" }),
    );

    expect(retryNotificationDelivery).toHaveBeenCalledWith(1102, undefined);
    expect(
      await screen.findByText("안내를 다시 보냈어요."),
    ).toBeInTheDocument();
    expect(screen.queryByRole("dialog", { name: "안내 발송 상세" })).toBeNull();
    expect(getFollowUpGuidances).toHaveBeenCalledTimes(2);
  });
});

describe("재안내와 넘겨받은 조건", () => {
  it("UT-FE-HEALTH-137 성공한 관리 중 안내의 재안내는 그 안내문을 검토 화면에서 열고, 완료된 건은 눌리지 않는다", async () => {
    vi.mocked(getFollowUpGuidances).mockResolvedValue(
      guidancePage([
        sentRow({ draftId: 1001 }),
        sentRow({
          notificationId: 1103,
          employeeName: "테스트직원삼",
          caseStatus: "COMPLETED",
          draftId: 1003,
        }),
      ]),
    );
    const user = userEvent.setup();
    renderPage();

    await screen.findByText("테스트직원삼");
    expect(
      screen.getByRole("button", { name: "테스트직원삼님 재안내" }),
    ).toBeDisabled();
    await user.click(
      screen.getByRole("button", { name: "테스트직원일님 재안내" }),
    );

    expect(await screen.findByText("검토 화면 1001")).toBeInTheDocument();
  });

  it("UT-FE-HEALTH-138 주소의 7일 미열람·시작일 조건으로 처음 부르고, 형식이 틀린 날짜는 버린다", async () => {
    renderPage("/health/guidance?unreadOver7Days=true&from=2026-01-01");

    await waitFor(() =>
      expect(getFollowUpGuidances).toHaveBeenCalledWith(
        expect.objectContaining({
          unreadOver7Days: true,
          from: "2026-01-01",
        }),
      ),
    );
    cleanup();

    renderPage("/health/guidance?from=abc");
    await waitFor(() =>
      expect(getFollowUpGuidances).toHaveBeenLastCalledWith(
        expect.objectContaining({ from: "", unreadOver7Days: undefined }),
      ),
    );
  });
});
