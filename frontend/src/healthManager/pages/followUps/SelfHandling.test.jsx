import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import DraftPanel from "../aiReviews/DraftPanel";
import ReviewSection from "../examResults/ReviewSection";
import GuidancePanel from "../guidances/GuidancePanel";
import CandidateTable from "./CandidateTable";
import FollowUpCasePanel from "./FollowUpCasePanel";

// 보건 담당자 본인 건 처리 규칙(이슈 #203). 서버가 준 selfHandlingBlocked·selfHandled에 따라 화면이 바뀐다.

// jsdom에는 <dialog>의 showModal이 없어서 열림만 흉내 낸다.
beforeEach(() => {
  HTMLDialogElement.prototype.showModal = vi.fn(function showModal() {
    this.setAttribute("open", "");
  });
  HTMLDialogElement.prototype.close = vi.fn(function close() {
    this.removeAttribute("open");
  });
});

const ready = (data) => ({ status: "ready", data });
const noop = () => {};

const caseDetail = (overrides = {}) => ({
  caseId: 901,
  status: "IN_PROGRESS",
  employee: { employeeNo: "TEST-0002", name: "테스트보건", department: null },
  judgments: ["GENERAL_DISEASE_SUSPECTED"],
  designatedAt: "2026-12-01T01:00:00Z",
  items: [],
  drafts: [],
  guidances: [],
  additionalExams: [
    { assignmentId: 302, roundNo: 1, dueOn: "2020-01-06", reviewStatus: null },
  ],
  consultations: [],
  checklistItems: [],
  ownRecord: true,
  selfHandlingBlocked: false,
  selfHandled: false,
  ...overrides,
});

const renderCase = (overrides) =>
  render(
    <MemoryRouter>
      <FollowUpCasePanel
        state={ready(caseDetail(overrides))}
        onRetry={noop}
        onClose={noop}
        onClosed={noop}
        onStale={noop}
      />
    </MemoryRouter>,
  );

const ACTION_NAMES = [
  "관리 완료",
  "AI 초안 만들기",
  "다시 알리기",
  "상담 등록",
];

describe("본인 건 처리", () => {
  it("UT-FE-HEALTH-125 혼자면 본인 사후관리 건의 처리 버튼이 보이고, 처리 전에는 본인 건으로만 표시한다", () => {
    renderCase();

    for (const name of ACTION_NAMES) {
      expect(screen.getByRole("button", { name })).toBeEnabled();
    }
    expect(screen.getByText("본인 건")).toBeInTheDocument();
    expect(screen.queryByText("본인 처리")).not.toBeInTheDocument();
  });

  it("UT-FE-HEALTH-126 다른 담당자가 있으면 본인 사후관리 건의 처리 버튼이 없고 이유를 알린다", () => {
    renderCase({ selfHandlingBlocked: true });

    for (const name of ACTION_NAMES) {
      expect(screen.queryByRole("button", { name })).not.toBeInTheDocument();
    }
    expect(
      screen.getByText(
        "다른 보건 담당자가 있어 본인 건은 직접 처리할 수 없어요.",
      ),
    ).toBeInTheDocument();
    expect(screen.queryByText("본인 처리")).not.toBeInTheDocument();
  });

  it("UT-FE-HEALTH-127 본인이 처리한 기록은 동료 화면에도 본인 처리로 표시한다", () => {
    renderCase({ ownRecord: false, selfHandled: true });
    expect(screen.getByText("본인 처리")).toBeInTheDocument();

    render(
      <ReviewSection
        detail={{
          latest: true,
          reviewStatus: "APPROVED",
          examinedOn: "2026-11-20",
          judgments: ["NORMAL_A"],
          ownRecord: false,
          reviews: [
            {
              reviewId: 11,
              action: "APPROVED",
              reviewedAt: "2026-12-17T05:00:00Z",
              selfHandled: true,
            },
          ],
        }}
        onReviewed={noop}
      />,
    );
    expect(screen.getByRole("list", { name: "검수 이력" })).toHaveTextContent(
      "본인 처리",
    );
  });

  it("UT-FE-HEALTH-128 혼자면 후보에 나온 본인 줄에 본인 건을 표시한다", () => {
    render(
      <CandidateTable
        rows={[
          {
            submissionId: 501,
            employeeName: "테스트보건",
            employeeNo: "TEST-0002",
            judgments: ["GENERAL_DISEASE_SUSPECTED"],
            approvedAt: "2026-12-17T05:00:00Z",
            ownRecord: true,
          },
        ]}
        onDesignate={vi.fn()}
      />,
    );

    expect(screen.getAllByText("본인 건").length).toBeGreaterThan(0);
  });

  it("UT-FE-HEALTH-129 다른 담당자가 있으면 본인 초안은 고치기·검토·발송이 모두 꺼진다", () => {
    render(
      <DraftPanel
        state={ready({
          draftId: 1001,
          employeeName: "테스트보건",
          caseStatus: "PENDING",
          judgments: [],
          generatedBody: "안내문(가짜)",
          editedBody: null,
          reviewedAt: null,
          sent: false,
          ownRecord: true,
          selfHandlingBlocked: true,
        })}
        onRetry={noop}
        onClose={noop}
        onSent={noop}
      />,
    );

    // 검토 전이라 "검토 완료"는 차단이 아니면 켜지는 상태다.
    for (const name of ["임시 저장", "검토 완료", "안내 보내기"]) {
      expect(screen.getByRole("button", { name })).toBeDisabled();
    }
    expect(screen.getByRole("textbox")).toHaveAttribute("readonly");
    expect(screen.getByText(/본인 건의 안내는 직접/)).toBeInTheDocument();
  });

  it("UT-FE-HEALTH-130 다른 담당자가 있으면 본인에게 가다 실패한 안내를 다시 보낼 수 없다", () => {
    render(
      <GuidancePanel
        state={ready({
          notificationId: 1101,
          employeeName: "테스트보건",
          caseStatus: "IN_PROGRESS",
          title: "안내(가짜)",
          body: "본문(가짜)",
          deliveries: [
            {
              deliveryStatus: "FAILED",
              attemptedAt: "2026-12-17T05:00:00Z",
            },
          ],
          ownRecord: true,
          selfHandlingBlocked: true,
          selfHandled: false,
        })}
        onRetryLoad={noop}
        onClose={noop}
        onRetry={noop}
      />,
    );

    expect(screen.getByRole("button", { name: "다시 보내기" })).toBeDisabled();
    expect(screen.getByText(/다시 보낼 수 없어요/)).toBeInTheDocument();
  });
});
