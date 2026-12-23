import styled from "styled-components";
import { Card, Stack, TextLink } from "../../components/ui";
import { PATHS } from "../../paths";

const Bar = styled.div`
  display: flex;
  gap: 2px;
  height: var(--space-lg);
  overflow: hidden;
  border-radius: var(--radius-full);
  background-color: var(--color-chart-track);
`;

const BarPart = styled.span`
  flex: ${({ $count }) => $count} 0 0;
  background-color: ${({ $color }) => $color};
`;

const Legend = styled.span`
  display: inline-flex;
  align-items: center;
  gap: var(--space-xs);
  margin-inline-end: var(--space-md);
  font-size: var(--font-size-caption);

  &::before {
    content: "";
    width: var(--space-sm);
    height: var(--space-sm);
    border-radius: var(--radius-full);
    background-color: ${({ $color }) => $color};
  }
`;

/** statusCounts: { status, label, color, count } 목록. 진행 상태별 인원을 막대로 보여 줘요. */
export default function FollowUpProgressCard({ statusCounts }) {
  return (
    <Card
      title="사후관리 진행 현황"
      actions={<TextLink to={PATHS.FOLLOW_UPS}>대상자 모두 보기</TextLink>}
    >
      <Stack>
        <Bar aria-hidden="true">
          {statusCounts.map(({ status, color, count }) => (
            <BarPart key={status} $count={count} $color={color} />
          ))}
        </Bar>
        <div>
          {statusCounts.map(({ status, label, color, count }) => (
            <Legend key={status} $color={color}>
              {label} {count}명
            </Legend>
          ))}
        </div>
      </Stack>
    </Card>
  );
}
