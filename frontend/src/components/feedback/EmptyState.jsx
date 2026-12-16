import { Inbox } from "lucide-react";
import styled from "styled-components";
import Icon from "../Icon";

const State = styled.div`
  display: grid;
  justify-items: center;
  gap: var(--space-sm);
  padding: var(--space-2xl);
  color: var(--color-text-muted);
  text-align: center;
`;

export default function EmptyState({
  title = "표시할 데이터가 없어요.",
  description,
  icon = Inbox,
  action,
  ...props
}) {
  return (
    <State {...props}>
      <Icon icon={icon} size="lg" />
      <h3>{title}</h3>
      {description && <p>{description}</p>}
      {action}
    </State>
  );
}
