import DataTable from "../../../components/display/DataTable";
import Button from "../../../components/form/Button";
import { Badge, ReadBadge } from "../../components/Badges";
import { NameButton } from "../../components/ui";
import { formatSubmittedAt } from "../examResults/examResultLabels";
import { canResendGuidance, canRetryGuidance } from "./guidanceLabels";

const getColumns = ({ onSelect, onRetry, onResend }) => [
  {
    key: "employeeName",
    header: "대상자",
    render: ({ notificationId, employeeName }) => (
      <NameButton type="button" onClick={() => onSelect(notificationId)}>
        {employeeName}
      </NameButton>
    ),
  },
  { key: "title", header: "안내 제목", render: ({ title }) => title },
  {
    key: "delivery",
    header: "발송",
    render: ({ deliveryStatus }) =>
      deliveryStatus === "SENT" ? (
        <Badge tone="success">발송 성공</Badge>
      ) : (
        <Badge tone="danger">발송 실패</Badge>
      ),
  },
  {
    key: "sentAt",
    header: "보낸 시각",
    render: ({ sentAt }) => formatSubmittedAt(sentAt),
  },
  {
    key: "read",
    header: "열람",
    // 열어 볼 수 있는 것은 발송에 성공한 안내뿐이라, 실패한 안내는 열람 여부를 말하지 않는다.
    render: ({ deliveryStatus, readAt }) =>
      deliveryStatus === "SENT" ? <ReadBadge isRead={readAt != null} /> : "-",
  },
  {
    key: "retry",
    header: "다시 보내기",
    render: (row) =>
      row.deliveryStatus === "FAILED" ? (
        <Button
          size="sm"
          variant="outline"
          disabled={!canRetryGuidance(row)}
          aria-label={`${row.employeeName}님 안내 다시 보내기`}
          onClick={() => onRetry(row)}
        >
          다시 보내기
        </Button>
      ) : (
        <Button
          size="sm"
          variant="outline"
          disabled={!canResendGuidance(row)}
          aria-label={`${row.employeeName}님 재안내`}
          onClick={() => onResend(row.draftId)}
        >
          재안내
        </Button>
      ),
  },
];

/** 안내 발송 이력 표. 실패한 안내에는 다시 보내기, 성공한 안내에는 재안내 버튼이 있고 완료·취소된 건은 꺼져 있어요. */
export default function GuidanceTable({ rows, onSelect, onRetry, onResend }) {
  return (
    <DataTable
      bleed
      label="안내 발송 이력"
      columns={getColumns({ onSelect, onRetry, onResend })}
      rows={rows}
      getRowKey={(row) => row.notificationId}
      emptyMessage="조건에 맞는 안내가 없어요."
    />
  );
}
