import { describe, expect, it, vi } from "vitest";
import client from "./client";
import { sendExamReminder } from "./examReminderApi";

vi.mock("./client", () => ({ default: { post: vi.fn() } }));

describe("examReminderApi", () => {
  it("UT-FE-HEALTH-116 추가검진 재안내는 본문 없이 보내고 data를 돌려준다", async () => {
    const data = { notificationId: 1201, deliveryStatus: "SENT" };
    vi.mocked(client.post).mockResolvedValue({ data: { data } });

    await expect(sendExamReminder(302)).resolves.toEqual(data);
    expect(client.post).toHaveBeenCalledWith("/exam-assignments/302/reminders");
  });
});
