import { beforeEach, describe, expect, it, vi } from "vitest";
import client from "./client";
import {
  createConsultation,
  updateConsultation,
} from "./followUpConsultationApi";

vi.mock("./client", () => ({ default: { post: vi.fn(), patch: vi.fn() } }));

beforeEach(() => {
  vi.mocked(client.post).mockReset();
  vi.mocked(client.patch).mockReset();
});

describe("상담 일정 API", () => {
  it("UT-FE-HEALTH-105 상담 등록은 건 주소로 POST하고 data를 돌려준다", async () => {
    client.post.mockResolvedValue({ data: { data: { consultationId: 1 } } });
    const body = { scheduledAt: "2099-01-05T05:00:00.000Z", location: "장소" };

    await expect(createConsultation(901, body)).resolves.toEqual({
      consultationId: 1,
    });
    expect(client.post).toHaveBeenCalledWith(
      "/follow-up-cases/901/consultations",
      body,
    );
  });

  it("UT-FE-HEALTH-106 상담 완료·취소는 상담 주소로 PATCH하고 data를 돌려준다", async () => {
    client.patch.mockResolvedValue({ data: { data: { status: "CANCELED" } } });

    await expect(
      updateConsultation(1301, { status: "CANCELED" }),
    ).resolves.toEqual({ status: "CANCELED" });
    expect(client.patch).toHaveBeenCalledWith("/follow-up-consultations/1301", {
      status: "CANCELED",
    });
  });
});
