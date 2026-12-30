import styled from "styled-components";
import Card from "../../components/display/Card";
import Chart from "../../components/display/Chart";

const Summary = styled.p`
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: var(--space-sm);
  margin-block-end: var(--space-md);
  color: var(--color-text-muted);

  strong {
    color: var(--color-text-strong);
    font-family: var(--font-family-number);
    font-size: var(--font-size-num-lg);
    line-height: var(--line-height-display);
  }
`;

const formatCount = (value) => `${value.toLocaleString("ko-KR")}명`;

function getComparison(current, previous) {
  const difference = current - previous;
  if (difference === 0) return "전월 대비 변동 없음";
  return `전월 대비 ${difference > 0 ? "+" : "-"}${formatCount(Math.abs(difference))}`;
}

/** 최근 6개월 누적 가입자 수(OPS-01-03). 지난달 말일 가입자가 0명이면 전월 대비를 숨긴다. */
export default function UsageTrendCard({ trends }) {
  const [previous, current] = trends
    .slice(-2)
    .map(({ registeredAccountCount }) => registeredAccountCount);

  return (
    <Card title="기업 이용 현황">
      <Summary>
        누적 가입자 <strong>{formatCount(current)}</strong>
        {previous > 0 && <span>{getComparison(current, previous)}</span>}
      </Summary>
      <Chart
        label="최근 6개월 누적 가입자 수"
        variant="columns"
        data={trends.map(({ yearMonth, registeredAccountCount }) => ({
          id: yearMonth,
          label: `${Number(yearMonth.slice(5))}월`,
          value: registeredAccountCount,
        }))}
        formatValue={formatCount}
      />
    </Card>
  );
}
