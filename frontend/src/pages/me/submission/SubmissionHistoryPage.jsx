import { useNavigate, useParams } from "react-router";
import styled from "styled-components";
import Card from "../../../components/display/Card";
import DataTable from "../../../components/display/DataTable";
import StatusBadge from "../../../components/display/StatusBadge";
import Alert from "../../../components/feedback/Alert";
import EmptyState from "../../../components/feedback/EmptyState";
import ErrorState from "../../../components/feedback/ErrorState";
import Skeleton from "../../../components/feedback/Skeleton";
import Button from "../../../components/form/Button";
import PageHeader from "../../../components/layout/PageHeader";
import { usePageBreadcrumbs } from "../../../routes/usePageBreadcrumbs";
import { formatDateTime, REVIEW_STATUS_VIEW } from "./reviewStatus";
import useSubmissionHistory from "./useSubmissionHistory";

const Sections = styled.div`
  display: grid;
  gap: var(--space-xl);
`;

const Current = styled.div`
  display: grid;
  justify-items: start;
  gap: var(--space-lg);
`;

const STATUS_MESSAGES = {
  EXTRACTING: "결과지 내용을 읽고 있어요.",
  PENDING_REVIEW: "보건 담당자의 확인을 기다리고 있어요.",
  APPROVED: "보건 담당자가 결과지 확인을 마쳤어요.",
  REJECTED: "결과지가 반려됐어요. 사유를 확인하고 다시 제출해 주세요.",
};

// 자동 읽기에 실패하고 아직 검수 전이면 서버가 재제출을 받는다.
function isUnreviewedExtractionFailure({ extraction, review }) {
  return extraction.status === "FAILED" && review.lastAction === null;
}

// 검수 상태만으로는 추출 실패와 승인 취소가 드러나지 않아 먼저 가려낸다.
function getStatusMessage({ extraction, review }) {
  if (review.lastAction === "APPROVAL_REVOKED") {
    return "검수 완료가 취소되어 보건 담당자가 다시 확인하고 있어요.";
  }
  if (isUnreviewedExtractionFailure({ extraction, review })) {
    return "결과지를 자동으로 읽지 못했어요. 보건 담당자가 원본을 직접 확인할 예정이에요. 선명한 파일로 다시 제출할 수도 있어요.";
  }
  return STATUS_MESSAGES[review.status];
}

function ReviewBadge({ status }) {
  const view = REVIEW_STATUS_VIEW[status];
  // 모르는 상태 값이 오면 값을 그대로 보여 주고 중립 색으로 둔다.
  return (
    <StatusBadge tone={view?.tone ?? "neutral"}>
      {view?.label ?? status}
    </StatusBadge>
  );
}

const COLUMNS = [
  { key: "originalFilename", header: "파일명" },
  {
    key: "submittedAt",
    header: "제출 시각",
    render: ({ submittedAt }) => formatDateTime(submittedAt),
  },
  {
    key: "reviewStatus",
    header: "상태",
    render: ({ reviewStatus }) => <ReviewBadge status={reviewStatus} />,
  },
];

function CurrentStatus({ submission, onResubmit }) {
  const { review } = submission;
  const revoked = review.lastAction === "APPROVAL_REVOKED";
  return (
    <Card title="현재 상태">
      <Current>
        <ReviewBadge status={review.status} />
        <p>{getStatusMessage(submission)}</p>
        {review.reason && (
          <Alert tone={revoked ? "info" : "error"}>
            {revoked ? "취소 사유" : "반려 사유"}: {review.reason}
          </Alert>
        )}
        {(review.status === "REJECTED" ||
          isUnreviewedExtractionFailure(submission)) && (
          <Button onClick={onResubmit}>다시 제출하기</Button>
        )}
      </Current>
    </Card>
  );
}

/** 제출 현황(EMP-01·02, /me/exams/:assignmentId/submissions). 상태, 반려 사유, 제출 이력을 보여 준다. */
export default function SubmissionHistoryPage() {
  const title = "제출 현황";
  const breadcrumbs = usePageBreadcrumbs(title);
  const navigate = useNavigate();
  const { assignmentId } = useParams();
  const { status, items, latest, errorMessage, reload } =
    useSubmissionHistory(assignmentId);
  const goSubmit = () => navigate(`/me/exams/${assignmentId}/submit`);

  return (
    <>
      <PageHeader title={title} breadcrumbs={breadcrumbs} />
      <Sections>
        {status === "loading" && (
          <Skeleton height="var(--layout-chart-height)" />
        )}
        {status === "error" && (
          <Card>
            <ErrorState
              title="제출 현황을 불러오지 못했어요."
              description={errorMessage}
              onRetry={reload}
            />
          </Card>
        )}
        {status === "success" &&
          (latest ? (
            <>
              <CurrentStatus submission={latest} onResubmit={goSubmit} />
              <Card title="제출 이력">
                <DataTable
                  label="결과지 제출 이력"
                  columns={COLUMNS}
                  rows={items}
                  bleed
                  getRowKey={(row) => row.submissionId}
                />
              </Card>
            </>
          ) : (
            <Card>
              <EmptyState
                title="아직 낸 결과지가 없어요."
                action={<Button onClick={goSubmit}>결과지 제출</Button>}
              />
            </Card>
          ))}
      </Sections>
    </>
  );
}
