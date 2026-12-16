import { X } from "lucide-react";
import styled from "styled-components";
import IconButton from "../form/IconButton";
import Alert from "./Alert";

const Container = styled.div`
  position: fixed;
  inset-inline-end: var(--space-xl);
  inset-block-end: var(--space-xl);
  z-index: 10;
  max-inline-size: min(360px, calc(100% - var(--space-2xl)));
  border-radius: var(--radius-sm);
  box-shadow: var(--shadow-card);

  &:empty {
    display: contents;
  }
`;

const Content = styled.div`
  display: flex;
  align-items: center;
  gap: var(--space-sm);
`;

const Dismiss = styled(IconButton)`
  color: inherit;
`;

export default function Toast({ tone = "info", children, onDismiss }) {
  const urgent = tone === "error" || tone === "danger";

  return (
    <Container role={urgent ? "alert" : "status"} aria-atomic="true">
      {children != null && (
        <Alert tone={tone} role={undefined}>
          <Content>
            <span>{children}</span>
            {onDismiss && (
              <Dismiss
                icon={X}
                size="sm"
                label="메시지 닫기"
                onClick={onDismiss}
              />
            )}
          </Content>
        </Alert>
      )}
    </Container>
  );
}
