import { fireEvent, render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  createConsultation,
  updateConsultation,
} from "../../../api/followUpConsultationApi";
import ConsultationSection from "./ConsultationSection";

vi.mock("../../../api/followUpConsultationApi", () => ({
  createConsultation: vi.fn(),
  updateConsultation: vi.fn(),
}));

// 화면이 브라우저 시간대가 아니라 한국 시간을 쓰는지 보려고 다른 시간대로 돌린다.
// 날짜 형식 도구는 컴포넌트를 불러올 때 만들어지므로, 불러오기 전에 바꿔야 한다.
vi.hoisted(() => {
  vi.stubEnv("TZ", "America/New_York");
});

beforeEach(() => {
  // jsdom에는 <dialog>의 showModal이 없어서 열림만 흉내 낸다.
  HTMLDialogElement.prototype.showModal = vi.fn(function showModal() {
    this.setAttribute("open", "");
  });
  HTMLDialogElement.prototype.close = vi.fn(function close() {
    this.removeAttribute("open");
  });
  vi.mocked(createConsultation).mockReset();
  vi.mocked(updateConsultation).mockReset();
  vi.stubEnv("TZ", "America/New_York");
});

afterEach(() => {
  vi.unstubAllEnvs();
  vi.useRealTimers();
});

const consultation = (overrides = {}) => ({
  consultationId: 1301,
  scheduledAt: "2099-01-04T15:30:00Z",
  location: "본관 건강관리실",
  completedAt: null,
  canceledAt: null,
  memo: null,
  ...overrides,
});

const renderSection = (props = {}) =>
  render(
    <ConsultationSection
      caseId={901}
      status="IN_PROGRESS"
      ownRecord={false}
      initialConsultations={[]}
      {...props}
    />,
  );

const fillForm = async (user, time, location) => {
  await user.click(screen.getByRole("button", { name: "상담 등록" }));
  fireEvent.change(screen.getByLabelText(/상담 날짜·시간/), {
    target: { value: time },
  });
  if (location) {
    await user.type(screen.getByLabelText(/장소/), location);
  }
  await user.click(screen.getByRole("button", { name: "등록하기" }));
};

const serverError = (message) => ({
  response: { status: 409, data: { error: { message } } },
});

describe("상담 일정", () => {
  it("UT-FE-HEALTH-107 상담 시각을 한국 시간으로 보여 주고 완료 메모를 함께 보여 준다", () => {
    renderSection({
      initialConsultations: [
        consultation({
          completedAt: "2099-01-04T16:10:00Z",
          memo: "확인한 메모",
        }),
      ],
    });

    expect(screen.getByText("2099.01.05 00:30")).toBeInTheDocument();
    expect(
      screen.getByText(/상담 완료 2099\.01\.05 01:10/),
    ).toBeInTheDocument();
    expect(screen.getByText(/확인한 메모/)).toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "상담 완료" }),
    ).not.toBeInTheDocument();
  });

  it("UT-FE-HEALTH-108 입력한 시각을 한국 시간으로 보고 등록해 목록에 추가한다", async () => {
    const user = userEvent.setup();
    createConsultation.mockResolvedValue({
      ...consultation(),
      deliveryStatus: "SENT",
    });
    renderSection();

    await fillForm(user, "2099-01-05T00:30", "본관 건강관리실");

    expect(createConsultation).toHaveBeenCalledWith(901, {
      scheduledAt: "2099-01-04T15:30:00.000Z",
      location: "본관 건강관리실",
    });
    expect(await screen.findByText("2099.01.05 00:30")).toBeInTheDocument();
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  });

  it("UT-FE-HEALTH-109 한국 시간으로 지난 시각은 보내지 않고 안내한다", async () => {
    // 한국 2027-01-05 12:00, 뉴욕 2027-01-04 22:00
    vi.useFakeTimers({ toFake: ["Date"] });
    vi.setSystemTime(new Date("2027-01-05T03:00:00Z"));
    const user = userEvent.setup();
    renderSection();

    await fillForm(user, "2027-01-05T11:59", "본관");

    expect(
      screen.getByText("지난 시각에는 상담을 등록할 수 없어요."),
    ).toBeInTheDocument();
    expect(createConsultation).not.toHaveBeenCalled();
  });

  it("UT-FE-HEALTH-110 장소가 비면 보내지 않는다", async () => {
    const user = userEvent.setup();
    renderSection();

    await fillForm(user, "2099-01-05T10:00", "");

    expect(screen.getByText("상담 장소를 입력해 주세요.")).toBeInTheDocument();
    expect(createConsultation).not.toHaveBeenCalled();
  });

  it("UT-FE-HEALTH-111 알림 발송에 실패하면 상담은 목록에 남기고 실패를 알린다", async () => {
    const user = userEvent.setup();
    createConsultation.mockResolvedValue({
      ...consultation(),
      deliveryStatus: "FAILED",
    });
    renderSection();

    await fillForm(user, "2099-01-05T00:30", "본관 건강관리실");

    expect(
      await screen.findByText(/알림을 보내지 못했어요/),
    ).toBeInTheDocument();
    expect(screen.getByText("2099.01.05 00:30")).toBeInTheDocument();
  });

  it("UT-FE-HEALTH-112 완료는 메모가 있어야 하고 끝나면 결과를 보여 준다", async () => {
    const user = userEvent.setup();
    updateConsultation.mockResolvedValue({
      status: "COMPLETED",
      memo: "안내함",
      completedAt: "2099-01-04T16:10:00Z",
      canceledAt: null,
    });
    renderSection({ initialConsultations: [consultation()] });

    await user.click(screen.getByRole("button", { name: "상담 완료" }));
    await user.click(screen.getByRole("button", { name: "완료 저장" }));
    expect(screen.getByText("상담 메모를 입력해 주세요.")).toBeInTheDocument();
    expect(updateConsultation).not.toHaveBeenCalled();

    await user.type(screen.getByLabelText(/상담 메모/), "  안내함  ");
    await user.click(screen.getByRole("button", { name: "완료 저장" }));

    expect(updateConsultation).toHaveBeenCalledWith(1301, {
      status: "COMPLETED",
      memo: "안내함",
    });
    expect(await screen.findByText(/메모: 안내함/)).toBeInTheDocument();
  });

  it("UT-FE-HEALTH-113 취소는 한 번 더 확인한 뒤 보내고 취소됨을 보여 준다", async () => {
    const user = userEvent.setup();
    updateConsultation.mockResolvedValue({
      status: "CANCELED",
      memo: null,
      completedAt: null,
      canceledAt: "2099-01-01T00:00:00Z",
    });
    renderSection({ initialConsultations: [consultation()] });

    await user.click(screen.getByRole("button", { name: "상담 취소" }));
    expect(updateConsultation).not.toHaveBeenCalled();
    await user.click(
      within(screen.getByRole("dialog")).getByRole("button", {
        name: "취소하기",
      }),
    );

    expect(updateConsultation).toHaveBeenCalledWith(1301, {
      status: "CANCELED",
    });
    expect(await screen.findByText(/취소됨/)).toBeInTheDocument();
  });

  it("UT-FE-HEALTH-114 서버가 거절하면 서버 문구를 보여 주고 목록을 바꾸지 않는다", async () => {
    const user = userEvent.setup();
    updateConsultation.mockRejectedValue(
      serverError("이미 완료된 상담입니다."),
    );
    renderSection({ initialConsultations: [consultation()] });

    await user.click(screen.getByRole("button", { name: "상담 완료" }));
    await user.type(screen.getByLabelText(/상담 메모/), "메모");
    await user.click(screen.getByRole("button", { name: "완료 저장" }));

    expect(
      await screen.findByText("이미 완료된 상담입니다."),
    ).toBeInTheDocument();
    expect(screen.queryByText(/메모: 메모/)).not.toBeInTheDocument();
  });

  it("UT-FE-HEALTH-115 관리 중이 아니거나 본인 건이면 등록 버튼이 없고 본인 건은 처리 버튼도 없다", () => {
    const { unmount } = renderSection({ status: "PENDING" });
    expect(
      screen.queryByRole("button", { name: "상담 등록" }),
    ).not.toBeInTheDocument();
    unmount();

    renderSection({
      ownRecord: true,
      initialConsultations: [consultation()],
    });
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });
});
