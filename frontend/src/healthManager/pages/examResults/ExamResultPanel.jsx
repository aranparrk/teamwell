import { useState } from "react";
import Alert from "../../../components/feedback/Alert";
import ErrorState from "../../../components/feedback/ErrorState";
import Spinner from "../../../components/feedback/Spinner";
import Button from "../../../components/form/Button";
import { getErrorMessage } from "../../../api/errorMessage";
import { getExamSubmissionPdf } from "../../../api/examSubmissionApi";
import { JudgmentBadges } from "../../components/Badges";
import ResultItems from "../../components/ResultItems";
import SidePanel from "../../components/SidePanel";
import {
  Body,
  Card,
  Muted,
  Row,
  SectionTitle,
  Stack,
} from "../../components/ui";
import { EXAM_TYPES, formatDate } from "../../rules";
import {
  EXTRACTION_ERROR_MESSAGES,
  EXTRACTION_FAILED_MESSAGE,
} from "./examResultLabels";
import ReviewSection from "./ReviewSection";

const EXTRACTION_MESSAGES = {
  PENDING: "아직 글자를 읽기 전이에요.",
  PROCESSING: "결과지 글자를 읽는 중이에요.",
  FAILED: "결과지 글자를 읽지 못했어요. 원본 PDF를 확인해 주세요.",
};

/**
 * 결과지 PDF를 받아 새 탭에서 열거나 파일로 저장한다.
 * 팝업 차단을 피하려고 보기는 클릭 직후 빈 탭을 먼저 연다.
 */
async function openPdf(submissionId, download, fallbackName) {
  const popup = download ? null : window.open("", "_blank");
  try {
    const { blob, filename } = await getExamSubmissionPdf(
      submissionId,
      download,
    );
    const url = URL.createObjectURL(blob);
    if (download) {
      const link = document.createElement("a");
      link.href = url;
      link.download = filename ?? fallbackName;
      link.click();
      setTimeout(() => URL.revokeObjectURL(url), 10000);
    } else if (popup) {
      popup.location.href = url;
    } else {
      // 탭을 열지 못하게 막혔으면 현재 탭 대신 파일로 저장한다.
      const link = document.createElement("a");
      link.href = url;
      link.download = filename ?? fallbackName;
      link.click();
    }
  } catch (error) {
    popup?.close();
    throw error;
  }
}

function PdfButtons({ detail }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const run = async (download) => {
    setBusy(true);
    setError("");
    try {
      await openPdf(
        detail.submissionId,
        download,
        `검진결과_${detail.submissionId}.pdf`,
      );
    } catch (requestError) {
      setError(getErrorMessage(requestError));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Stack $gap="sm">
      <Row>
        <Button variant="secondary" disabled={busy} onClick={() => run(false)}>
          결과지 보기
        </Button>
        <Button variant="secondary" disabled={busy} onClick={() => run(true)}>
          결과지 내려받기
        </Button>
      </Row>
      {error && <Alert tone="error">{error}</Alert>}
    </Stack>
  );
}

function PanelBody({ detail, notice, onReviewed }) {
  const { employee, extractionStatus } = detail;
  const failed = extractionStatus === "FAILED";
  const pendingReview =
    detail.latest && detail.reviewStatus === "PENDING_REVIEW";
  // 확인 대기면 이유별 안내를 보여 줘요. 이름 확인 코드는 읽기에 성공한 결과지에도 있어요.
  const codeMessage =
    pendingReview && detail.extractionErrorCode
      ? (EXTRACTION_ERROR_MESSAGES[detail.extractionErrorCode] ??
        EXTRACTION_FAILED_MESSAGE)
      : null;
  const extractionMessage =
    codeMessage ?? EXTRACTION_MESSAGES[extractionStatus];
  // 읽기에 실패한 결과지는 위 안내와 같은 뜻이라 다시 띄우지 않아요.
  const valuesMissing =
    detail.needsCheck &&
    !failed &&
    (detail.examinedOn == null || detail.judgments.length === 0);

  return (
    <Stack $gap="section">
      {notice && <Alert tone="success">{notice}</Alert>}
      <Alert>이 창이나 결과지를 열면 열람 기록이 남습니다.</Alert>

      <Card>
        <Row $justify="space-between">
          <div>
            <SectionTitle>{employee.name}</SectionTitle>
            <Muted>
              {employee.employeeNo} · {employee.department ?? "부서 없음"} ·{" "}
              {EXAM_TYPES[detail.examType]} {detail.roundNo}회차 · 검진일{" "}
              {formatDate(detail.examinedOn)}
            </Muted>
          </div>
          <JudgmentBadges codes={detail.judgments} emptyText="판정 확인 전" />
        </Row>
      </Card>

      {extractionMessage && (
        <Alert tone={failed ? "error" : codeMessage ? "warning" : "info"}>
          {extractionMessage}
        </Alert>
      )}
      {valuesMissing && (
        <Alert tone="warning">
          검진일이나 판정을 기계가 읽지 못했어요. 원본 PDF와 비교해 주세요.
        </Alert>
      )}

      {detail.items.length > 0 && (
        <Stack $gap="sm">
          <SectionTitle>주요 검진 수치</SectionTitle>
          <ResultItems items={detail.items} />
        </Stack>
      )}

      {detail.overallFinding && (
        <Stack $gap="sm">
          <SectionTitle>종합 소견 (의사가 쓴 원문)</SectionTitle>
          <Body>{detail.overallFinding}</Body>
        </Stack>
      )}

      <PdfButtons detail={detail} />
      <ReviewSection detail={detail} onReviewed={onReviewed} />
    </Stack>
  );
}

/**
 * 검진 결과 상세 창. state는 { status: "loading" | "ready" | "error", data, error }.
 * 상세는 서버가 열람 기록을 남기므로, 창을 열 때 한 번만 불러온다(부르는 쪽은 클릭 처리에서 호출).
 * state.notice는 방금 처리한 결과 안내 문구다. onReviewed(message)는 승인·반려·취소가 성공했을 때 부른다.
 */
export default function ExamResultPanel({
  state,
  onRetry,
  onClose,
  onReviewed,
}) {
  return (
    <SidePanel
      title="검진 결과 상세"
      description="검진 결과와 판정을 확인하세요."
      onClose={onClose}
    >
      {state.status === "loading" && (
        <Spinner label="결과지를 불러오고 있어요." />
      )}
      {state.status === "error" && (
        <ErrorState
          title="결과지를 불러오지 못했어요."
          description={getErrorMessage(state.error)}
          onRetry={onRetry}
        />
      )}
      {state.status === "ready" && (
        <PanelBody
          detail={state.data}
          notice={state.notice}
          onReviewed={onReviewed}
        />
      )}
    </SidePanel>
  );
}
