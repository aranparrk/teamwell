import { useEffect, useId, useRef } from "react";
import { X } from "lucide-react";
import styled from "styled-components";
import IconButton from "../../components/form/IconButton";

const Dialog = styled.dialog`
  width: min(620px, 100%);
  max-width: none;
  height: 100dvh;
  max-height: none;
  margin: 0 0 0 auto;
  padding: var(--space-xl);
  border: 0;
  background-color: var(--color-surface);
  color: var(--color-text);

  &::backdrop {
    background-color: var(--color-backdrop);
  }
`;

const Header = styled.header`
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-md);
  margin-block-end: var(--space-panel);

  h2 {
    font-size: var(--font-size-modal-title);
    line-height: var(--line-height-modal-title);
  }

  p {
    margin-block-start: var(--space-xs);
    color: var(--color-text-muted);
  }
`;

/** 화면 오른쪽에 열리는 상세 창이에요. 열고 싶을 때만 렌더링해요. */
export default function SidePanel({ title, description, onClose, children }) {
  const dialogRef = useRef(null);
  const titleId = useId();

  useEffect(() => {
    const dialog = dialogRef.current;
    dialog.showModal();
    return () => dialog.close();
  }, []);

  return (
    <Dialog
      ref={dialogRef}
      aria-labelledby={titleId}
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
    >
      <Header>
        <div>
          <h2 id={titleId}>{title}</h2>
          <p>{description}</p>
        </div>
        <IconButton icon={X} size="sm" label="상세 창 닫기" onClick={onClose} />
      </Header>
      {children}
    </Dialog>
  );
}
