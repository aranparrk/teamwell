import Button from "../form/Button";
import Modal from "./Modal";

export default function ConfirmDialog({
  open,
  title,
  children,
  onCancel,
  onConfirm,
  confirmLabel = "확인",
  cancelLabel = "취소",
  variant = "primary",
  loading = false,
}) {
  return (
    <Modal
      open={open}
      title={title}
      onClose={onCancel}
      closeLabel={cancelLabel}
      actions={
        <Button variant={variant} loading={loading} onClick={onConfirm}>
          {confirmLabel}
        </Button>
      }
    >
      {children}
    </Modal>
  );
}
