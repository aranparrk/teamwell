import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getExamAssignments } from "../../api/examAssignmentApi";
import { getMyDashboard } from "../../api/myDashboardApi";
import { getMyExamResults } from "../../api/myExamResultApi";
import ExamScheduleBanner from "./ExamScheduleBanner";
import MyHealthHomePage from "./MyHealthHomePage";

vi.mock("../../api/examAssignmentApi", () => ({
  getExamAssignments: vi.fn(),
}));
vi.mock("../../api/myDashboardApi", () => ({ getMyDashboard: vi.fn() }));
vi.mock("../../api/myExamResultApi", () => ({ getMyExamResults: vi.fn() }));
vi.mock("../../routes/usePageBreadcrumbs", () => ({
  usePageBreadcrumbs: (title) => [{ label: "TeamWell" }, { label: title }],
}));

const SAMPLE_ITEMS = [
  {
    assignmentId: 12,
    examYear: 2026,
    examType: "REGULAR",
    roundNo: 1,
    scheduledOn: "2026-12-28",
    dueOn: "2026-12-31",
    reportedExamOn: null,
    attendanceStatus: "NOT_EXAMINED",
    completedAt: null,
  },
  {
    assignmentId: 8,
    examYear: 2025,
    examType: "REGULAR",
    roundNo: 1,
    scheduledOn: "2025-09-12",
    dueOn: "2025-12-31",
    reportedExamOn: "2025-09-12",
    attendanceStatus: "COMPLETED",
    completedAt: "2025-09-20T01:00:00Z",
  },
];

describe("ExamScheduleBanner", () => {
  it("UT-FE-EMP-006 남은 일수와 날짜를 보여 준다", () => {
    render(
      <ExamScheduleBanner
        assignment={SAMPLE_ITEMS[0]}
        today={new Date(2026, 11, 22)}
      />,
    );

    expect(
      screen.getByRole("heading", { name: "다음 건강검진이 6일 남았어요." }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("img", { name: "검진까지 D-6" }),
    ).toBeInTheDocument();
    expect(screen.getByText("2026-12-31")).toBeInTheDocument();
  });

  it("UT-FE-EMP-007 일정이 없으면 안내 문구를 보여 준다", () => {
    render(<ExamScheduleBanner assignment={null} />);

    expect(
      screen.getByRole("heading", { name: "진행 중인 검진 일정이 없어요." }),
    ).toBeInTheDocument();
  });

  it.each([
    [
      "제출 기한까지 9일 남았어요.",
      new Date(2026, 11, 22),
      "제출 기한까지 D-9",
    ],
    ["오늘이 제출 기한이에요.", new Date(2026, 11, 31), "제출 기한까지 D-Day"],
    ["제출 기한이 2일 지났어요.", new Date(2027, 0, 2), "제출 기한까지 D+2"],
  ])(
    "UT-FE-EMP-010 예정일 없이 제출 기한만 있으면 기한까지 남은 날로 알린다: %s",
    (title, today, dayLabel) => {
      render(
        <ExamScheduleBanner
          assignment={{ ...SAMPLE_ITEMS[0], scheduledOn: null }}
          today={today}
        />,
      );

      expect(screen.getByRole("heading", { name: title })).toBeInTheDocument();
      expect(screen.getByRole("img", { name: dayLabel })).toBeInTheDocument();
    },
  );
});

// 일정 목록의 결과지 제출 버튼이 화면 이동을 써서 라우터 안에서 그린다.
function renderPage() {
  render(
    <MemoryRouter>
      <MyHealthHomePage />
    </MemoryRouter>,
  );
}

describe("MyHealthHomePage", () => {
  beforeEach(() => {
    vi.mocked(getExamAssignments).mockReset();
    vi.mocked(getMyExamResults).mockReset();
    vi.mocked(getMyExamResults).mockResolvedValue({ items: [], totalPages: 0 });
    vi.mocked(getMyDashboard).mockReset();
    vi.mocked(getMyDashboard).mockResolvedValue({
      currentExam: null,
      followUp: {
        activeCaseCount: 0,
        checklistTotal: 0,
        checklistCompleted: 0,
      },
      nextConsultation: null,
      unreadNotificationCount: 0,
    });
  });

  it("UT-FE-EMP-008 검진 일정 목록과 수검 상태를 글자로 보여 준다", async () => {
    vi.mocked(getExamAssignments).mockResolvedValue({ items: SAMPLE_ITEMS });
    renderPage();

    expect(await screen.findByText("2026년 정기검진 1차")).toBeInTheDocument();
    expect(screen.getByText("미수검")).toBeInTheDocument();
    expect(screen.getByText("수검 완료")).toBeInTheDocument();
  });

  it("UT-FE-EMP-009 불러오기에 실패하면 오류를 알리고 다시 시도할 수 있다", async () => {
    vi.mocked(getExamAssignments)
      .mockRejectedValueOnce(new Error("network"))
      .mockResolvedValueOnce({ items: SAMPLE_ITEMS });
    renderPage();

    expect(
      await screen.findByText("검진 일정을 불러오지 못했어요."),
    ).toBeInTheDocument();

    await userEvent.click(screen.getByRole("button", { name: "다시 시도" }));

    expect(await screen.findByText("2026년 정기검진 1차")).toBeInTheDocument();
  });

  it("UT-FE-EMP-040 요약을 불러오지 못해도 검진 일정은 그대로 보인다", async () => {
    vi.mocked(getMyDashboard).mockRejectedValue(new Error("network"));
    vi.mocked(getExamAssignments).mockResolvedValue({ items: SAMPLE_ITEMS });
    renderPage();

    expect(
      await screen.findByText("내 건강 요약을 불러오지 못했어요."),
    ).toBeInTheDocument();
    expect(await screen.findByText("2026년 정기검진 1차")).toBeInTheDocument();
  });

  it("UT-FE-EMP-047 가장 최근 검진 결과 1건을 판정과 함께 보여 준다", async () => {
    vi.mocked(getExamAssignments).mockResolvedValue({ items: [] });
    vi.mocked(getMyExamResults).mockResolvedValue({
      items: [
        {
          submissionId: 31,
          examYear: 2025,
          examType: "REGULAR",
          examinedOn: "2025-09-12",
          judgments: ["NORMAL_A"],
        },
      ],
      totalPages: 3,
    });
    renderPage();

    expect(await screen.findByText("2025년 정기검진")).toBeInTheDocument();
    expect(screen.getByText("정상A")).toBeInTheDocument();
    expect(screen.getByText("검진일 2025-09-12")).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: "결과 보기" }),
    ).toBeInTheDocument();
    expect(getMyExamResults).toHaveBeenCalledWith({ page: 0, size: 1 });
  });

  it("UT-FE-EMP-048 최근 결과를 불러오지 못해도 검진 일정은 그대로 보인다", async () => {
    vi.mocked(getExamAssignments).mockResolvedValue({ items: SAMPLE_ITEMS });
    vi.mocked(getMyExamResults).mockRejectedValue(new Error("network"));
    renderPage();

    expect(
      await screen.findByText("최근 검진 결과를 불러오지 못했어요."),
    ).toBeInTheDocument();
    expect(await screen.findByText("2026년 정기검진 1차")).toBeInTheDocument();
  });
});
