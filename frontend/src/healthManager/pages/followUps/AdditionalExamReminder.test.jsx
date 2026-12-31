import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { sendExamReminder } from "../../../api/examReminderApi";
import AdditionalExamReminder from "./AdditionalExamReminder";

vi.mock("../../../api/examReminderApi", () => ({
  sendExamReminder: vi.fn(),
}));

const exam = (overrides = {}) => ({
  assignmentId: 302,
  dueOn: "2000-01-03",
  reviewStatus: null,
  ...overrides,
});

const button = () => screen.queryByRole("button", { name: "다시 알리기" });

describe("AdditionalExamReminder", () => {
  beforeEach(() => {
    vi.mocked(sendExamReminder).mockReset();
  });

  it("UT-FE-HEALTH-119 관리 중이고 기한이 지난 미제출·반려 추가검진에만 다시 알리기를 보여 준다", () => {
    const cases = [
      ["IN_PROGRESS", exam(), true],
      ["IN_PROGRESS", exam({ reviewStatus: "REJECTED" }), true],
      ["IN_PROGRESS", exam({ reviewStatus: "PENDING_REVIEW" }), false],
      ["IN_PROGRESS", exam({ reviewStatus: "APPROVED" }), false],
      ["IN_PROGRESS", exam({ dueOn: "2999-01-01" }), false],
      ["PENDING", exam(), false],
      ["COMPLETED", exam(), false],
      ["CANCELED", exam(), false],
    ];
    for (const [caseStatus, value, visible] of cases) {
      const view = render(
        <AdditionalExamReminder caseStatus={caseStatus} exam={value} />,
      );
      expect(button() !== null).toBe(visible);
      view.unmount();
    }
  });

  it("UT-FE-HEALTH-120 누르면 해당 추가검진으로 보내고, 보내는 동안 막으며, 결과를 보여 준다", async () => {
    let finish;
    vi.mocked(sendExamReminder).mockReturnValue(
      new Promise((resolve) => {
        finish = resolve;
      }),
    );
    const user = userEvent.setup();
    render(<AdditionalExamReminder caseStatus="IN_PROGRESS" exam={exam()} />);

    await user.click(button());
    expect(sendExamReminder).toHaveBeenCalledWith(302);
    expect(button()).toBeDisabled();

    finish({ notificationId: 1201, deliveryStatus: "SENT" });
    expect(await screen.findByText("다시 알렸어요.")).toBeInTheDocument();
    expect(button()).toBeEnabled();
  });

  it("UT-FE-HEALTH-121 발송 실패와 서버 오류를 성공으로 보여 주지 않는다", async () => {
    vi.mocked(sendExamReminder)
      .mockResolvedValueOnce({ deliveryStatus: "FAILED" })
      .mockRejectedValueOnce({
        response: {
          status: 409,
          data: {
            error: {
              code: "INVALID_STATE",
              message: "이미 결과지를 낸 추가검진입니다.",
            },
          },
        },
      });
    const user = userEvent.setup();
    render(<AdditionalExamReminder caseStatus="IN_PROGRESS" exam={exam()} />);

    await user.click(button());
    expect(
      await screen.findByText("알림을 만들었지만 보내지 못했어요."),
    ).toBeInTheDocument();
    expect(screen.queryByText("다시 알렸어요.")).toBeNull();

    await user.click(button());
    expect(
      await screen.findByText("이미 결과지를 낸 추가검진입니다."),
    ).toBeInTheDocument();
  });
});
