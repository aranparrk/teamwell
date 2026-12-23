import DataTable from "../../../components/display/DataTable";
import { ReadBadge } from "../../components/Badges";
import { Card, TextLink } from "../../components/ui";
import { PATHS } from "../../paths";
import { formatSubmittedAt } from "../examResults/examResultLabels";

const columns = [
  { key: "name", header: "대상자", render: ({ employeeName }) => employeeName },
  { key: "title", header: "안내 제목", render: ({ title }) => title },
  {
    key: "sentAt",
    header: "보낸 날짜",
    render: ({ sentAt }) => formatSubmittedAt(sentAt),
  },
  {
    key: "readAt",
    header: "열람 여부",
    render: ({ readAt }) => <ReadBadge isRead={readAt != null} />,
  },
];

/** 대시보드에 최근 보낸 안내 몇 건만 보여 줘요. rows는 서버의 recentGuidances예요. */
export default function RecentGuidanceCard({ rows }) {
  return (
    <Card
      title="최근 건강관리 안내"
      actions={<TextLink to={PATHS.GUIDANCE}>안내 모두 보기</TextLink>}
    >
      <DataTable
        bleed
        label="최근 건강관리 안내"
        columns={columns}
        rows={rows}
        getRowKey={(row) => row.notificationId}
        emptyMessage="아직 보낸 안내가 없어요."
      />
    </Card>
  );
}
