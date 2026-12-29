import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { beforeAll, beforeEach, describe, expect, it, vi } from "vitest";
import { getExamAssignment } from "../../../api/examAssignmentApi";
import { submitExamResult } from "../../../api/myExamSubmissionApi";
import { CONSENT_POLICY } from "./consentPolicy";
import ExamSubmissionPage from "./ExamSubmissionPage";

vi.mock("../../../api/examAssignmentApi", () => ({
  getExamAssignment: vi.fn(),
}));
vi.mock("../../../api/myExamSubmissionApi", () => ({
  submitExamResult: vi.fn(),
}));
vi.mock("../../../routes/usePageBreadcrumbs", () => ({
  usePageBreadcrumbs: (title) => [{ label: "TeamWell" }, { label: title }],
}));

const ASSIGNMENT = {
  assignmentId: 12,
  examYear: 2026,
  examType: "REGULAR",
  roundNo: 1,
  dueOn: "2026-12-31",
  reportedExamOn: "2026-12-15",
  attendanceStatus: "PENDING_CONFIRMATION",
};
const PDF = new File(["%PDF-1.7"], "가짜.pdf", { type: "application/pdf" });
const PHOTOS = ["가짜1.jpg", "가짜2.jpg", "가짜3.jpg"].map(
  (name) => new File(["x"], name, { type: "image/jpeg" }),
);

function renderPage() {
  render(
    <MemoryRouter initialEntries={["/me/exams/12/submit"]}>
      <Routes>
        <Route
          path="/me/exams/:assignmentId/submit"
          element={<ExamSubmissionPage />}
        />
        <Route path="/me" element={<p>나의 건강 홈 화면</p>} />
        <Route
          path="/me/exams/:assignmentId/submissions"
          element={<p>제출 현황 화면</p>}
        />
      </Routes>
    </MemoryRouter>,
  );
}

async function openConsent() {
  await userEvent.upload(await screen.findByLabelText(/검진 결과지/), PDF);
  await userEvent.click(screen.getByRole("button", { name: "제출하기" }));
}

async function agreeAndSubmit() {
  await userEvent.click(screen.getByRole("checkbox"));
  await userEvent.click(screen.getByRole("button", { name: "동의하고 제출" }));
}

async function choosePhotoMethod() {
  vi.mocked(getExamAssignment).mockResolvedValue({
    ...ASSIGNMENT,
    photoSubmissionEnabled: true,
  });
  renderPage();
  await userEvent.click(await screen.findByRole("radio", { name: "사진" }));
}

describe("ExamSubmissionPage", () => {
  // jsdom은 <dialog>의 열기·닫기 함수와 미리보기 주소를 지원하지 않아 테스트에서만 채운다.
  beforeAll(() => {
    URL.createObjectURL = vi.fn(() => "blob:fake");
    URL.revokeObjectURL = vi.fn();
    HTMLDialogElement.prototype.showModal = function showModal() {
      this.open = true;
    };
    HTMLDialogElement.prototype.close = function close() {
      this.open = false;
    };
  });

  beforeEach(() => {
    vi.mocked(getExamAssignment).mockReset().mockResolvedValue(ASSIGNMENT);
    vi.mocked(submitExamResult).mockReset();
  });

  it("UT-FE-EMP-017 동의해야 제출할 수 있고, 접수되면 완료를 알린다", async () => {
    vi.mocked(submitExamResult).mockResolvedValue({ submissionId: 31 });
    renderPage();
    await openConsent();

    expect(screen.getByText("보유 및 이용 기간")).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: "동의하고 제출" }),
    ).toBeDisabled();
    await agreeAndSubmit();

    expect(await screen.findByText(/결과지를 접수했어요/)).toBeInTheDocument();
    expect(submitExamResult).toHaveBeenCalledWith(12, {
      file: PDF,
      examinedOn: "2026-12-15",
      consentPolicyVersion: CONSENT_POLICY.version,
    });

    await userEvent.click(
      screen.getByRole("button", { name: "나의 건강 홈으로" }),
    );
    expect(screen.getByText("나의 건강 홈 화면")).toBeInTheDocument();
  });

  it("UT-FE-EMP-018 동의 팝업을 취소하면 보내지 않고, 다시 열면 동의가 풀려 있다", async () => {
    renderPage();
    await openConsent();
    await userEvent.click(screen.getByRole("checkbox"));
    await userEvent.click(screen.getAllByRole("button", { name: "취소" })[1]);

    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    expect(submitExamResult).not.toHaveBeenCalled();

    await userEvent.click(screen.getByRole("button", { name: "제출하기" }));
    expect(screen.getByRole("checkbox")).not.toBeChecked();
  });

  it("UT-FE-EMP-019 파일을 고르지 않으면 동의 팝업을 열지 않고 안내한다", async () => {
    renderPage();
    await userEvent.click(
      await screen.findByRole("button", { name: "제출하기" }),
    );

    expect(screen.getByText("PDF 파일을 선택해 주세요.")).toBeInTheDocument();
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  });

  it("UT-FE-EMP-020 서버가 거절하면 서버가 준 문구를 보여 주고 완료로 바꾸지 않는다", async () => {
    const message = "이미 낸 결과지를 읽고 있습니다.";
    vi.mocked(submitExamResult).mockRejectedValue({
      response: { data: { error: { code: "INVALID_STATE", message } } },
    });
    renderPage();
    await openConsent();
    await agreeAndSubmit();

    expect(await screen.findByText(message)).toBeInTheDocument();
    expect(screen.queryByText(/결과지를 접수했어요/)).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "동의하고 제출" })).toBeEnabled();
  });

  it("UT-FE-EMP-021 일정을 불러오지 못하면 다시 시도할 수 있다", async () => {
    vi.mocked(getExamAssignment)
      .mockReset()
      .mockRejectedValueOnce(new Error("network"))
      .mockResolvedValueOnce(ASSIGNMENT);
    renderPage();

    await userEvent.click(
      await screen.findByRole("button", { name: "다시 시도" }),
    );
    expect(await screen.findByText("결과지 올리기")).toBeInTheDocument();
  });
  it("UT-FE-EMP-059 사진 제출이 꺼져 있으면 사진 선택이 보이지 않는다", async () => {
    renderPage();

    expect(await screen.findByLabelText(/검진 결과지/)).toHaveAttribute(
      "accept",
      "application/pdf",
    );
    expect(screen.queryByRole("radio")).not.toBeInTheDocument();
  });

  it("UT-FE-EMP-060 순서를 바꾸고 한 장을 빼면 보이는 순서대로 보낸다", async () => {
    vi.mocked(submitExamResult).mockReturnValue(new Promise(() => {}));
    await choosePhotoMethod();
    const input = screen.getByLabelText(/검진 결과지/);
    await userEvent.upload(input, PHOTOS.slice(0, 2));
    await userEvent.upload(input, PHOTOS[2]);

    await userEvent.click(screen.getByRole("button", { name: "3쪽 위로" }));
    await userEvent.click(screen.getByRole("button", { name: "1쪽 빼기" }));
    expect(URL.revokeObjectURL).toHaveBeenCalled();
    await userEvent.click(screen.getByRole("button", { name: "제출하기" }));
    await agreeAndSubmit();

    expect(submitExamResult).toHaveBeenCalledWith(12, {
      photos: [PHOTOS[2], PHOTOS[1]],
      examinedOn: "2026-12-15",
      consentPolicyVersion: CONSENT_POLICY.version,
    });
    expect(screen.getByRole("status")).toHaveTextContent("합치고 있어요");
  });

  it("UT-FE-EMP-061 잘못된 사진이면 동의 팝업을 열지 않고 안내한다", async () => {
    await choosePhotoMethod();
    await userEvent.upload(
      screen.getByLabelText(/검진 결과지/),
      new File([], "빈사진.jpg", { type: "image/jpeg" }),
    );
    await userEvent.click(screen.getByRole("button", { name: "제출하기" }));

    expect(screen.getByRole("alert")).toHaveTextContent("빈 사진");
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  });

  it("UT-FE-EMP-062 PDF로 바꿔 제출하면 PDF만 보낸다", async () => {
    vi.mocked(submitExamResult).mockResolvedValue({ submissionId: 31 });
    await choosePhotoMethod();
    await userEvent.upload(screen.getByLabelText(/검진 결과지/), PHOTOS[0]);

    await userEvent.click(screen.getByRole("radio", { name: "PDF 파일" }));
    await openConsent();
    await agreeAndSubmit();

    expect(submitExamResult).toHaveBeenCalledWith(12, {
      file: PDF,
      examinedOn: "2026-12-15",
      consentPolicyVersion: CONSENT_POLICY.version,
    });

    await userEvent.click(
      await screen.findByRole("button", { name: "제출 현황 보기" }),
    );
    expect(screen.getByText("제출 현황 화면")).toBeInTheDocument();
  });
});
