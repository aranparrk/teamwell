import styled from "styled-components";
import Icon from "../Icon";
import { getStatusIcon, getStatusTone } from "../statusTones";

const Message = styled.div`
  display: flex;
  align-items: flex-start;
  gap: var(--space-sm);
  padding: var(--space-md) var(--space-lg);
  border-radius: var(--radius-sm);
  background: var(--color-${({ $tone }) => $tone}-bg);
  color: var(--color-${({ $tone }) => $tone}-text);
`;

export default function Alert({ tone = "info", children, ...props }) {
  const status = getStatusTone(tone, "info");

  return (
    <Message
      $tone={status}
      role={status === "error" ? "alert" : "status"}
      {...props}
    >
      <Icon icon={getStatusIcon(status)} size="sm" />
      <div>{children}</div>
    </Message>
  );
}
