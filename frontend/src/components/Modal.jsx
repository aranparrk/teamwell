import { useEffect, useId, useRef } from "react";
import styled from "styled-components";
import Button from "./Button";

const Dialog = styled.dialog`
  width: min(440px, calc(100% - 32px));
  box-sizing: border-box;
  padding: 24px;
  border: 1px solid #e7e3f1;
  border-radius: 12px;
  background-color: #fff;
  color: #211746;
  text-align: left;

  &::backdrop {
    background-color: rgb(33 23 70 / 45%);
  }
`;

const Title = styled.h2`
  margin: 0 0 12px;
  font-size: 1.25rem;
`;

const Footer = styled.footer`
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 20px;
`;

export default function Modal({ open, title, onClose, children, actions }) {
  const dialogRef = useRef(null);
  const titleId = useId();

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
      aria-labelledby={titleId}
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
    >
      <Title id={titleId}>{title}</Title>
      {children}

      <Footer>
        <Button variant="secondary" onClick={onClose} autoFocus>
          닫기
        </Button>
        {actions}
      </Footer>
    </Dialog>
  );
}
