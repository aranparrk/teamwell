import styled from "styled-components";
import Icon from "../Icon";
import Card from "./Card";

const Container = styled(Card)`
  display: flex;
  align-items: center;
  gap: var(--space-grid);
  min-height: var(--layout-stat-height);
  padding: var(--space-panel);
`;

const IconTile = styled.span`
  display: grid;
  flex: 0 0 auto;
  place-items: center;
  width: var(--layout-menu-height);
  aspect-ratio: 1;
  border-radius: var(--radius-md);
  background: var(--color-lavender);
  color: var(--color-brand);
`;

const Label = styled.h2`
  margin-block-end: var(--space-xs);
  color: var(--color-text-caption);
  font-size: var(--font-size-caption);
  line-height: var(--line-height-caption);
  font-weight: var(--font-weight-regular);
`;

const Value = styled.p`
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: var(--space-xs);
  color: var(--color-text-strong);
  font-family: var(--font-family-number);
  font-size: var(--font-size-num-lg);
  font-weight: var(--font-weight-bold);
  line-height: var(--line-height-display);
  font-variant-numeric: tabular-nums;
`;

const Unit = styled.span`
  font-family: var(--font-family-base);
  font-size: var(--font-size-caption);
  font-weight: var(--font-weight-semibold);
`;

const Description = styled.p`
  margin-block-start: var(--space-xs);
  color: var(--color-text-muted);
`;

export default function StatCard({
  label,
  value,
  unit,
  icon,
  description,
  ...props
}) {
  return (
    <Container {...props}>
      {icon && (
        <IconTile>
          <Icon icon={icon} size="menu" />
        </IconTile>
      )}
      <div>
        <Label>{label}</Label>
        <Value>
          {value}
          {unit && <Unit>{unit}</Unit>}
        </Value>
        {description && <Description>{description}</Description>}
      </div>
    </Container>
  );
}
