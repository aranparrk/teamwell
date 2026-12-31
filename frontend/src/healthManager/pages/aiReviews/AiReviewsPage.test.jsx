import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { StrictMode } from "react";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  getFollowUpDraft,
  getFollowUpDrafts,
  sendFollowUpGuidance,
  updateFollowUpDraft,
} from "../../../api/followUpDraftApi";
import AiReviewsPage from "./AiReviewsPage";

// 서버를 부르지 않고 API 결과를 직접 정한다.
vi.mock("../../../api/followUpDraftApi", () => ({
  getFollowUpDrafts: vi.fn(),
  getFollowUpDraft: vi.fn(),
  updateFollowUpDraft: vi.fn(),
  sendFollowUpGuidance: vi.fn(),
}));

// jsdom에는 <dialog>의 showModal이 없어서 열림만 흉내 낸다.
beforeEach(() => {
  HTMLDialogElement.prototype.showModal = vi.fn(function showModal() {
    this.setAttribute("open", "");
  });
  HTMLDialogElement.prototype.close = vi.fn(function close() {
    this.removeAttribute("open");
  });
  vi.mocked(getFollowUpDrafts).mockReset();
  vi.mocked(getFollowUpDraft).mockReset();
  vi.mocked(updateFollowUpDraft).mockReset();
  vi.mocked(sendFollowUpGuidance).mockReset();
  vi.mocked(getFollowUpDrafts).mockResolvedValue(draftPage([draftRow()]));
  vi.mocked(getFollowUpDraft).mockResolvedValue(draftDetail());
});

const ORIGINAL = "안녕하세요 {employeeName}님, 원본(가짜)";

const draftRow = (overrides = {}) => ({
  draftId: 1001,
  caseId: 901,
  employeeName: "테스트직원일",
  createdAt: "2026-12-17T05:25:00Z",
  reviewedAt: null,
  sent: false,
  ...overrides,
});

const draftPage = (items) => ({
  items,
  page: 0,
  size: 10,
  totalCount: items.length,
  totalPages: items.length ? 1 : 0,
});

const draftDetail = (overrides = {}) => ({
  draftId: 1001,
  caseId: 901,
  employeeName: "테스트직원일",
  caseStatus: "PENDING",
  judgments: ["GENERAL_DISEASE_SUSPECTED"],
  overallFinding: "테스트용 종합 소견",
  aiSummary: "테스트용 AI 요약",
  generatedBody: ORIGINAL,
  editedBody: null,
  sourceReferences: [{ title: "테스트용 지침 문서" }],
  reviewedAt: null,
  reviewedByName: null,
  sent: false,
  ...overrides,
});

const sentResult = (overrides = {}) => ({
  notificationId: 1101,
  deliveryStatus: "SENT",
  caseStatus: "IN_PROGRESS",
  additionalExam: { assignmentId: 302, roundNo: 1, dueOn: "2027-01-18" },
  ...overrides,
});

const serverError = (status, code, message) => ({
  response: { status, data: { error: { code, message } } },
});

const REVIEWED_AT = "2026-12-17T05:28:00Z";

const renderPage = (entry = "/health/ai-reviews", wrapper) =>
  render(
    <MemoryRouter initialEntries={[entry]}>
      <AiReviewsPage />
    </MemoryRouter>,
    { wrapper },
  );

// 목록 표에도 같은 배지 글자가 있어서, 상세 창 안에서만 찾는다.
const panel = () =>
  within(screen.getByRole("dialog", { name: "안내 초안 검토" }));

// 목록에서 이름을 눌러 상세 창을 연다. 안내문 칸이 보일 때까지 기다린다.
async function openDraft(user) {
  await user.click(await screen.findByRole("button", { name: "테스트직원일" }));
  return screen.findByRole("textbox", { name: "안내문" });
}

// 검토 완료된 초안을 열고 "안내 보내기"(또는 재안내) 창을 연다.
async function openSendModal(user, detailOverrides = {}) {
  vi.mocked(getFollowUpDraft).mockResolvedValue(
    draftDetail({ reviewedAt: REVIEWED_AT, ...detailOverrides }),
  );
  renderPage();
  await openDraft(user);
  const sendButton = screen.getByRole("button", { name: /^(재)?안내 보내기$/ });
  await user.click(sendButton);
  return screen.findByRole("dialog", { name: /^(재)?안내 보내기$/ });
}

describe("AI 분석 및 검토 화면 목록", () => {
  it("UT-FE-HEALTH-057 보내지 않은 초안을 이름·검토 상태와 함께 보여 주고 미발송 조건으로 부른다", async () => {
    renderPage();

    const table = await screen.findByRole("region", { name: "안내 초안 목록" });
    expect(within(table).getByText("테스트직원일")).toBeInTheDocument();
    expect(within(table).getByText("검토 전")).toBeInTheDocument();
    expect(within(table).getByText("발송 전")).toBeInTheDocument();
    expect(getFollowUpDrafts).toHaveBeenCalledWith({
      unsent: true,
      page: 0,
      size: 10,
    });
  });

  it("UT-FE-HEALTH-058 초안이 없으면 빈 목록 안내를 보여 준다", async () => {
    vi.mocked(getFollowUpDrafts).mockResolvedValue(draftPage([]));

    renderPage();

    expect(
      await screen.findByText("아직 검토할 안내 초안이 없어요."),
    ).toBeInTheDocument();
  });

  it("UT-FE-HEALTH-059 목록을 못 불러오면 서버 문구와 다시 시도 버튼을 보여 주고 누르면 다시 받는다", async () => {
    vi.mocked(getFollowUpDrafts).mockRejectedValueOnce(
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
});

describe("안내 초안 상세 창", () => {
  it("UT-FE-HEALTH-060 이름을 누르면 상세를 한 번만 불러와 소견·AI 요약·원본·참고 근거를 보여 주고 열람 기록 안내를 함께 보인다", async () => {
    const user = userEvent.setup();

    renderPage();
    const textbox = await openDraft(user);

    expect(getFollowUpDraft).toHaveBeenCalledTimes(1);
    expect(getFollowUpDraft).toHaveBeenCalledWith(1001);
    expect(
      screen.getByText("이 창을 열면 근거 결과지의 열람 기록이 남습니다."),
    ).toBeInTheDocument();
    expect(screen.getByText("일반 질환의심")).toBeInTheDocument();
    expect(screen.getByText("테스트용 종합 소견")).toBeInTheDocument();
    expect(screen.getByText("테스트용 AI 요약")).toBeInTheDocument();
    expect(screen.getByText("테스트용 지침 문서")).toBeInTheDocument();
    expect(screen.getByText(ORIGINAL, { selector: "p" })).toBeInTheDocument();
    // 고치지 않은 초안은 AI 원본을 고쳐 쓸 칸의 처음 글로 쓴다.
    expect(textbox).toHaveValue(ORIGINAL);
  });

  it("UT-FE-HEALTH-061 상세를 못 불러오면 서버 문구만 보여 주고 안내문 칸은 보여 주지 않는다", async () => {
    vi.mocked(getFollowUpDraft).mockRejectedValue(
      serverError(500, "INTERNAL_ERROR", "잠시 후 다시 시도해 주세요."),
    );
    const user = userEvent.setup();

    renderPage();
    await user.click(
      await screen.findByRole("button", { name: "테스트직원일" }),
    );

    expect(
      await screen.findByText("잠시 후 다시 시도해 주세요."),
    ).toBeInTheDocument();
    expect(screen.queryByRole("textbox", { name: "안내문" })).toBeNull();
    expect(screen.queryByText("테스트용 AI 요약")).toBeNull();
  });
});

describe("초안 저장·검토 완료", () => {
  it("UT-FE-HEALTH-062 임시 저장은 고친 글만 보내고 검토 완료로 보지 않아 보내기가 막혀 있다", async () => {
    vi.mocked(updateFollowUpDraft).mockResolvedValue({
      draftId: 1001,
      editedBody: "수정한 안내문(가짜)",
      reviewedAt: null,
    });
    const user = userEvent.setup();

    renderPage();
    const textbox = await openDraft(user);
    // 고치기 전에는 임시 저장을 할 수 없다.
    expect(screen.getByRole("button", { name: "임시 저장" })).toBeDisabled();
    await user.clear(textbox);
    await user.type(textbox, "수정한 안내문(가짜)");
    await user.click(screen.getByRole("button", { name: "임시 저장" }));

    expect(updateFollowUpDraft).toHaveBeenCalledWith(1001, {
      editedBody: "수정한 안내문(가짜)",
    });
    expect(await screen.findByText(/임시 저장했어요/)).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "안내 보내기" })).toBeDisabled();
    expect(panel().getByText("검토 전")).toBeInTheDocument();
  });

  it("UT-FE-HEALTH-063 고치지 않고 검토 완료를 누르면 reviewCompleted=true만 보내고(AI 원본을 수정본으로 복사하지 않음) 성공하면 보내기 버튼이 열린다", async () => {
    vi.mocked(updateFollowUpDraft).mockResolvedValue({
      draftId: 1001,
      editedBody: null,
      reviewedAt: REVIEWED_AT,
    });
    const user = userEvent.setup();

    renderPage();
    await openDraft(user);
    await user.click(screen.getByRole("button", { name: "검토 완료" }));

    expect(updateFollowUpDraft).toHaveBeenCalledWith(1001, {
      reviewCompleted: true,
    });
    await waitFor(() =>
      expect(screen.getByRole("button", { name: "안내 보내기" })).toBeEnabled(),
    );
    expect(screen.getByRole("button", { name: "검토 완료" })).toBeDisabled();
  });

  it("UT-FE-HEALTH-064 검토 완료 뒤 글을 고치면 바로 보내기가 막히고, 고친 글을 저장하면 검토 완료 표시가 풀린다", async () => {
    vi.mocked(getFollowUpDraft).mockResolvedValue(
      draftDetail({ editedBody: "검토한 글(가짜)", reviewedAt: REVIEWED_AT }),
    );
    vi.mocked(updateFollowUpDraft).mockResolvedValue({
      draftId: 1001,
      editedBody: "검토한 글(가짜) 추가",
      reviewedAt: null,
    });
    const user = userEvent.setup();

    renderPage();
    const textbox = await openDraft(user);
    expect(screen.getByRole("button", { name: "안내 보내기" })).toBeEnabled();
    // 검토 완료 상태에서는 "검토 완료" 버튼이 막혀 있다.
    expect(screen.getByRole("button", { name: "검토 완료" })).toBeDisabled();

    await user.type(textbox, " 추가");

    expect(screen.getByRole("button", { name: "안내 보내기" })).toBeDisabled();
    expect(panel().getByText("저장 전")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "임시 저장" }));

    expect(await screen.findByText(/임시 저장했어요/)).toBeInTheDocument();
    expect(panel().getByText("검토 전")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "검토 완료" })).toBeEnabled();
    expect(screen.getByRole("button", { name: "안내 보내기" })).toBeDisabled();
  });

  it("UT-FE-HEALTH-065 검토 완료 전에는 안내 보내기 버튼이 막혀 있다", async () => {
    const user = userEvent.setup();

    renderPage();
    await openDraft(user);

    expect(screen.getByRole("button", { name: "안내 보내기" })).toBeDisabled();
  });

  it("UT-FE-HEALTH-066 이미 안내를 보낸 초안은 고칠 수 없고 재안내만 보낼 수 있다", async () => {
    vi.mocked(getFollowUpDraft).mockResolvedValue(
      draftDetail({
        caseStatus: "IN_PROGRESS",
        reviewedAt: REVIEWED_AT,
        sent: true,
      }),
    );
    const user = userEvent.setup();

    renderPage();
    const textbox = await openDraft(user);

    expect(textbox).toHaveAttribute("readonly");
    expect(screen.queryByRole("button", { name: "임시 저장" })).toBeNull();
    expect(screen.queryByRole("button", { name: "검토 완료" })).toBeNull();
    expect(screen.getByText(/이미 안내를 보낸 초안이라/)).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "재안내 보내기" })).toBeEnabled();
  });

  it("UT-FE-HEALTH-077 글을 고친 뒤 검토 완료를 누르면 고친 글과 reviewCompleted=true를 함께 보낸다", async () => {
    vi.mocked(updateFollowUpDraft).mockResolvedValue({
      draftId: 1001,
      editedBody: "수정한 안내문(가짜)",
      reviewedAt: REVIEWED_AT,
    });
    const user = userEvent.setup();

    renderPage();
    const textbox = await openDraft(user);
    await user.clear(textbox);
    await user.type(textbox, "수정한 안내문(가짜)");
    await user.click(screen.getByRole("button", { name: "검토 완료" }));

    expect(updateFollowUpDraft).toHaveBeenCalledWith(1001, {
      editedBody: "수정한 안내문(가짜)",
      reviewCompleted: true,
    });
    await waitFor(() =>
      expect(screen.getByRole("button", { name: "안내 보내기" })).toBeEnabled(),
    );
  });

  it("UT-FE-HEALTH-078 이미 저장해 둔 수정본을 더 고치지 않고 검토 완료하면 reviewCompleted=true만 보낸다", async () => {
    vi.mocked(getFollowUpDraft).mockResolvedValue(
      draftDetail({ editedBody: "임시 저장한 글(가짜)" }),
    );
    vi.mocked(updateFollowUpDraft).mockResolvedValue({
      draftId: 1001,
      editedBody: "임시 저장한 글(가짜)",
      reviewedAt: REVIEWED_AT,
    });
    const user = userEvent.setup();

    renderPage();
    const textbox = await openDraft(user);
    expect(textbox).toHaveValue("임시 저장한 글(가짜)");
    await user.click(screen.getByRole("button", { name: "검토 완료" }));

    expect(updateFollowUpDraft).toHaveBeenCalledWith(1001, {
      reviewCompleted: true,
    });
    await waitFor(() =>
      expect(screen.getByRole("button", { name: "안내 보내기" })).toBeEnabled(),
    );
    expect(textbox).toHaveValue("임시 저장한 글(가짜)");
  });
});

describe("안내 보내기 창", () => {
  it("UT-FE-HEALTH-067 안내 전 건이면 병원 검사 질문을 보이고(질환의심은 체크, 유질환자만이면 해제) 관리 중 건이면 질문이 없다", async () => {
    const user = userEvent.setup();

    // 질환의심: 기본으로 체크
    let dialog = await openSendModal(user);
    expect(within(dialog).getByRole("textbox")).toHaveValue(
      "건강검진 사후관리 안내",
    );
    expect(within(dialog).getByRole("checkbox")).toBeChecked();
    cleanupRender();

    // 유질환자만: 체크 해제
    dialog = await openSendModal(user, { judgments: ["UNDER_TREATMENT"] });
    expect(within(dialog).getByRole("checkbox")).not.toBeChecked();
    cleanupRender();

    // 질환의심과 유질환자가 함께면 체크 해제
    dialog = await openSendModal(user, {
      judgments: ["GENERAL_DISEASE_SUSPECTED", "UNDER_TREATMENT"],
    });
    expect(within(dialog).getByRole("checkbox")).not.toBeChecked();
    cleanupRender();

    // 관리 중: 질문 없음, 재안내 창
    dialog = await openSendModal(user, { caseStatus: "IN_PROGRESS" });
    expect(within(dialog).queryByRole("checkbox")).toBeNull();
    expect(
      within(dialog).getByRole("button", { name: "다시 보내기" }),
    ).toBeInTheDocument();
  });

  it("UT-FE-HEALTH-068 제목이 비어 있으면 서버를 부르지 않고 안내한다", async () => {
    const user = userEvent.setup();

    const dialog = await openSendModal(user);
    await user.clear(within(dialog).getByRole("textbox"));
    await user.click(within(dialog).getByRole("button", { name: "보내기" }));

    expect(
      within(dialog).getByText("안내 제목을 입력해 주세요."),
    ).toBeInTheDocument();
    expect(sendFollowUpGuidance).not.toHaveBeenCalled();
  });

  it("UT-FE-HEALTH-069 발송에 성공하면 창이 닫히고 추가검진 제출 기한을 알려 주며 상태와 목록을 새로 받는다", async () => {
    vi.mocked(sendFollowUpGuidance).mockResolvedValue(sentResult());
    const user = userEvent.setup();

    const dialog = await openSendModal(user);
    await user.click(within(dialog).getByRole("button", { name: "보내기" }));

    expect(sendFollowUpGuidance).toHaveBeenCalledWith(901, {
      draftId: 1001,
      title: "건강검진 사후관리 안내",
      needsAdditionalExam: true,
    });
    expect(
      await screen.findByText(
        "안내를 보냈어요. 병원 검사 결과지 제출 기한은 2027.01.18이에요.",
      ),
    ).toBeInTheDocument();
    expect(screen.queryByRole("dialog", { name: "안내 보내기" })).toBeNull();
    expect(screen.getByText("관리 중")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "재안내 보내기" })).toBeEnabled();
    await waitFor(() => expect(getFollowUpDrafts).toHaveBeenCalledTimes(2));
  });

  it("UT-FE-HEALTH-070 deliveryStatus가 FAILED면 성공으로 보이지 않고 실패 안내를 보이며 창을 닫지 않는다", async () => {
    vi.mocked(sendFollowUpGuidance).mockResolvedValue(
      sentResult({
        deliveryStatus: "FAILED",
        caseStatus: "PENDING",
        additionalExam: null,
      }),
    );
    const user = userEvent.setup();

    const dialog = await openSendModal(user);
    await user.click(within(dialog).getByRole("button", { name: "보내기" }));

    expect(
      await within(dialog).findByText(/직원에게 보내지 못했어요/),
    ).toBeInTheDocument();
    expect(screen.queryByText(/안내를 보냈어요/)).toBeNull();
    expect(screen.getByRole("dialog", { name: "안내 보내기" })).toBeVisible();
    expect(getFollowUpDrafts).toHaveBeenCalledTimes(1);
    expect(
      within(dialog).getByRole("button", { name: "보내기" }),
    ).toBeEnabled();
  });

  it("UT-FE-HEALTH-071 요청을 보내는 동안에는 보내기 버튼을 막아 두 번 눌리지 않게 한다", async () => {
    let finish;
    vi.mocked(sendFollowUpGuidance).mockReturnValue(
      new Promise((resolve) => {
        finish = resolve;
      }),
    );
    const user = userEvent.setup();

    const dialog = await openSendModal(user);
    await user.click(within(dialog).getByRole("button", { name: "보내기" }));

    expect(
      within(dialog).getByRole("button", { name: "보내기" }),
    ).toBeDisabled();
    await user.click(within(dialog).getByRole("button", { name: "보내기" }));
    expect(sendFollowUpGuidance).toHaveBeenCalledTimes(1);

    finish(sentResult());
    expect(await screen.findByText(/안내를 보냈어요/)).toBeInTheDocument();
  });

  it("UT-FE-HEALTH-072 서버가 거절하면(409 등) 서버 문구를 보여 주고 다시 누를 수 있으며, 관리 중 건은 병원 검사 여부를 보내지 않는다", async () => {
    vi.mocked(sendFollowUpGuidance).mockRejectedValue(
      serverError(
        409,
        "INVALID_STATE",
        "검토 완료한 초안만 보낼 수 있습니다. 검토 완료 후 다시 시도해 주세요.",
      ),
    );
    const user = userEvent.setup();

    const dialog = await openSendModal(user, { caseStatus: "IN_PROGRESS" });
    await user.click(
      within(dialog).getByRole("button", { name: "다시 보내기" }),
    );

    expect(
      await within(dialog).findByText(
        "검토 완료한 초안만 보낼 수 있습니다. 검토 완료 후 다시 시도해 주세요.",
      ),
    ).toBeInTheDocument();
    expect(sendFollowUpGuidance).toHaveBeenCalledWith(901, {
      draftId: 1001,
      title: "건강검진 사후관리 안내",
    });
    expect(
      within(dialog).getByRole("button", { name: "다시 보내기" }),
    ).toBeEnabled();
    expect(screen.queryByText(/안내를 보냈어요/)).toBeNull();
  });
});

// 한 테스트 안에서 화면을 다시 그릴 때 앞 화면을 치운다.
function cleanupRender() {
  document.body.innerHTML = "";
}

describe("직접 작성한 안내문과 바로 열기", () => {
  it("UT-FE-HEALTH-133 다른 화면에서 넘겨받은 안내문은 상세를 한 번만 불러와 바로 연다", async () => {
    // StrictMode는 effect를 두 번 실행하므로, 열람 기록이 두 번 남지 않는지 함께 본다.
    renderPage(
      { pathname: "/health/ai-reviews", state: { draftId: 1001 } },
      StrictMode,
    );

    expect(
      await screen.findByRole("textbox", { name: "안내문" }),
    ).toBeInTheDocument();
    expect(getFollowUpDraft).toHaveBeenCalledTimes(1);
    expect(getFollowUpDraft).toHaveBeenCalledWith(1001);
  });

  it("UT-FE-HEALTH-134 직접 작성한 글은 직접 작성 표시를 보이고 AI 요약·참고 근거·AI 원본을 숨긴다", async () => {
    vi.mocked(getFollowUpDraft).mockResolvedValue(
      draftDetail({ source: "MANUAL", aiSummary: null }),
    );
    const user = userEvent.setup();
    renderPage();

    await openDraft(user);

    expect(panel().getByText("직접 작성")).toBeInTheDocument();
    for (const title of ["AI 요약", "참고 근거", "AI 원본 안내문"]) {
      expect(panel().queryByText(title)).toBeNull();
    }
  });

  it("UT-FE-HEALTH-135 완료된 건의 안내문은 읽기만 되고 저장·검토·보내기 버튼이 없다", async () => {
    vi.mocked(getFollowUpDraft).mockResolvedValue(
      draftDetail({
        caseStatus: "COMPLETED",
        reviewedAt: REVIEWED_AT,
        sent: true,
      }),
    );
    const user = userEvent.setup();
    renderPage();

    const textbox = await openDraft(user);

    expect(textbox).toHaveAttribute("readonly");
    expect(panel().getByText(/안내를 보낼 수 없어요/)).toBeInTheDocument();
    expect(
      panel().queryByRole("button", { name: /보내기|임시 저장|검토 완료/ }),
    ).toBeNull();
  });
});
