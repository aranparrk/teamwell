import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getMyConsultations } from "../../../api/myConsultationApi";
import ConsultationSchedule from "./ConsultationSchedule";

vi.mock("../../../api/myConsultationApi", () => ({
  getMyConsultations: vi.fn(),
}));

function consultation(consultationId, status, overrides) {
  return {
    consultationId,
    caseId: 7,
    scheduledAt: "2027-01-20T05:00:00Z",
    location: `예시 장소 ${consultationId}`,
    status,
    ...overrides,
  };
}

describe("ConsultationSchedule", () => {
  beforeEach(() => {
    vi.mocked(getMyConsultations).mockReset();
  });

  it("UT-FE-EMP-066 이 사후관리의 상담만 한국 시각·장소·상태와 함께 보여 준다", async () => {
    vi.mocked(getMyConsultations).mockResolvedValue({
      items: [
        consultation(1, "SCHEDULED"),
        consultation(2, "COMPLETED"),
        consultation(3, "CANCELED"),
        consultation(4, "SCHEDULED", { caseId: 8 }),
      ],
    });
    render(<ConsultationSchedule caseId={7} />);

    expect(await screen.findByText("예시 장소 1")).toBeInTheDocument();
    expect(screen.getAllByText("2027-01-20 14:00")).toHaveLength(3);
    expect(screen.getByText("예정")).toBeInTheDocument();
    expect(screen.getByText("상담 완료")).toBeInTheDocument();
    expect(screen.getByText("취소됨")).toBeInTheDocument();
    expect(screen.queryByText("예시 장소 4")).not.toBeInTheDocument();
  });

  it("UT-FE-EMP-067 조회에 실패하면 서버 문구를 보여 주고, 다시 시도해 상담이 없으면 없다고 알린다", async () => {
    vi.mocked(getMyConsultations)
      .mockRejectedValueOnce({
        response: { data: { error: { message: "예시 오류 문구" } } },
      })
      .mockResolvedValueOnce({ items: [] });
    render(<ConsultationSchedule caseId={7} />);

    expect(await screen.findByText("예시 오류 문구")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "다시 시도" }));
    expect(
      await screen.findByText("등록된 상담 일정이 없어요."),
    ).toBeInTheDocument();
  });
});
