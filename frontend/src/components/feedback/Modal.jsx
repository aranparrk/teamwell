import { useEffect, useId, useRef } from "react";
import { X } from "lucide-react";
import styled from "styled-components";
import Button from "../form/Button";
import IconButton from "../form/IconButton";

const Dialog = styled.dialog`
  width: min(
    ${({ $wide }) => ($wide ? "var(--layout-dialog-wide)" : "var(--layout-dialog-max-width)")},
    calc(100% - var(--space-2xl))
  );
  padding: var(--space-xl);
  border: 1px solid var(--color-line);
  border-radius: var(--radius-lg);
  background: var(--color-surface);
  color: var(--color-text);
  box-shadow: var(--shadow-modal);
  text-align: left;

  &::backdrop {
    background: var(--color-backdrop);
    backdrop-filter: blur(2px);
  }
`;

const Header = styled.header`
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-md);
  margin-block-end: var(--space-panel);
`;

const Close = styled(IconButton)`
  flex: 0 0 auto;
  background: var(--color-surface-tint);
`;

const Description = styled.p`
  margin-block-start: var(--space-xs);
  color: var(--color-text-muted);
`;

const Title = styled.h2`
  font-size: var(--font-size-modal-title);
  line-height: var(--line-height-modal-title);
`;

const Footer = styled.footer`
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: var(--space-sm);
  margin-top: var(--space-xl);
`;

export default function Modal({
  open,
  title,
  description,
  size = "sm",
  onClose,
  children,
  actions,
  closeLabel = "닫기",
}) {
  const dialogRef = useRef(null);
  const titleId = useId();
  const descriptionId = `${titleId}-description`;

  useEffect(() => {
    const dialog = dialogRef.current;

    if (open && !dialog.open) {
      dialog.showModal();
    }

    if (!open && dialog.open) {
      dialog.close();
    }
  }, [open]);

  return (
    <Dialog
      ref={dialogRef}
      $wide={size === "lg"}
      aria-labelledby={titleId}
      aria-describedby={description ? descriptionId : undefined}
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
    >
      <Header>
        <div>
          <Title id={titleId}>{title}</Title>
          {description && (
            <Description id={descriptionId}>{description}</Description>
          )}
        </div>
        <Close icon={X} size="sm" label="대화상자 닫기" onClick={onClose} />
      </Header>
      {children}

      <Footer>
        <Button variant="secondary" onClick={onClose} autoFocus>
          {closeLabel}
        </Button>
        {actions}
      </Footer>
    </Dialog>
  );
}
