import styled from "styled-components";
import Icon from "../Icon";
import { getStatusIcon, getStatusTone } from "../statusTones";

const Badge = styled.span`
  display: inline-flex;
  align-items: center;
  gap: var(--space-xs);
  justify-content: center;
  padding: var(--space-xs) var(--space-sm);
  border-radius: var(--radius-full);
  background: ${({ $tone }) =>
    $tone === "neutral" ? "var(--color-bg)" : `var(--color-${$tone}-bg)`};
  color: ${({ $tone }) =>
    $tone === "neutral"
      ? "var(--color-text-muted)"
      : `var(--color-${$tone}-text)`};
  font-size: var(--font-size-table-head);
  line-height: 1;
  font-weight: var(--font-weight-semibold);
  white-space: nowrap;
`;

export default function StatusBadge({
  tone = "neutral",
  showIcon = true,
  children,
  ...props
}) {
  const status = getStatusTone(tone, "neutral");
  const icon = getStatusIcon(status);

  return (
    <Badge {...props} $tone={status}>
      {showIcon && icon && <Icon icon={icon} size="sm" />}
      {children}
    </Badge>
  );
}
