import DataTable from "../../../components/display/DataTable";
import { Badge } from "../../components/Badges";
import { NameButton } from "../../components/ui";
import { formatSubmittedAt } from "../examResults/examResultLabels";
import { DRAFT_SOURCES } from "../followUps/followUpLabels";

const getColumns = (onSelect) => [
  {
    key: "employeeName",
    header: "대상자",
    render: ({ draftId, employeeName }) => (
      <NameButton type="button" onClick={() => onSelect(draftId)}>
        {employeeName}
      </NameButton>
    ),
  },
  {
    key: "createdAt",
    header: "초안 만든 시각",
    render: ({ createdAt }) => formatSubmittedAt(createdAt),
  },
  {
    key: "source",
    header: "작성",
    render: ({ source }) => DRAFT_SOURCES[source],
  },
  {
    key: "review",
    header: "검토",
    render: ({ reviewedAt }) =>
      reviewedAt ? (
        <Badge tone="success">검토 완료</Badge>
      ) : (
        <Badge tone="warning">검토 전</Badge>
      ),
  },
  {
    key: "sent",
    header: "발송",
    render: ({ sent }) => (
      <Badge tone="neutral">{sent ? "발송함" : "발송 전"}</Badge>
    ),
  },
];

/** 보내기 전인 안내 초안 표. 이름을 누르면 onSelect(초안 번호)를 불러 상세 창을 열어요. */
export default function DraftTable({ rows, onSelect }) {
  return (
    <DataTable
      bleed
      label="안내 초안 목록"
      columns={getColumns(onSelect)}
      rows={rows}
      getRowKey={(row) => row.draftId}
      emptyMessage="아직 검토할 안내 초안이 없어요."
    />
  );
}
