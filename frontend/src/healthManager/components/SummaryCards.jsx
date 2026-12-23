import styled from "styled-components";
import StatCard from "../../components/display/StatCard";

const List = styled.div`
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: var(--space-grid);
`;

const AlertValue = styled.span`
  color: var(--color-error-text);
`;

/** items: { label, value, unit, alert } 목록. alert가 참이면 숫자를 빨갛게 보여 줘요. */
export default function SummaryCards({ items }) {
  return (
    <List>
      {items.map(({ label, value, unit, alert }) => (
        <StatCard
          key={label}
          label={label}
          value={alert ? <AlertValue>{value}</AlertValue> : value}
          unit={unit}
        />
      ))}
    </List>
  );
}
