import { useState } from "react";
import styled from "styled-components";
import Alert from "../../../components/feedback/Alert";
import Modal from "../../../components/feedback/Modal";
import Button from "../../../components/form/Button";
import Checkbox from "../../../components/form/Checkbox";
import { CONSENT_POLICY } from "./consentPolicy";

const Policy = styled.dl`
  display: grid;
  gap: var(--space-md);
  margin: 0 0 var(--space-lg);
  padding: var(--space-lg);
  border-radius: var(--radius-sm);
  background: var(--color-surface-tint);

  dt {
    font-weight: var(--font-weight-semibold);
  }

  dd {
    margin: var(--space-xs) 0 0;
    color: var(--color-text-muted);
    line-height: var(--line-height-body-long);
  }
`;

const MessageArea = styled.div`
  margin-block-start: var(--space-lg);
`;

/**
 * 제출 건별 건강정보 동의 팝업(EMP-02). 동의해야 제출 버튼이 열리고, 닫으면 파일을 보내지 않는다.
 * 열 때마다 새로 그려야(조건부 렌더링) 이전 동의가 남지 않는다.
 * @param {{ submitting: boolean, submittingMessage?: string, errorMessage: string | null, onClose: () => void, onAgree: () => void }} props
 */
export default function ConsentModal({
  submitting,
  submittingMessage,
  errorMessage,
  onClose,
  onAgree,
}) {
  const [agreed, setAgreed] = useState(false);

  return (
    <Modal
      open
      size="lg"
      title="건강정보 처리 동의"
      description="결과지를 제출할 때마다 동의를 받고 있어요."
      closeLabel="취소"
      onClose={() => {
        // 보내는 중에 닫으면 접수됐는지 알 수 없게 되므로 막는다.
        if (!submitting) onClose();
      }}
      actions={
        <Button disabled={!agreed} loading={submitting} onClick={onAgree}>
          동의하고 제출
        </Button>
      }
    >
      <Policy>
        {CONSENT_POLICY.sections.map(({ title, body }) => (
          <div key={title}>
            <dt>{title}</dt>
            <dd>{body}</dd>
          </div>
        ))}
      </Policy>
      <Checkbox
        label="위 내용을 확인했고, 건강정보 처리에 동의해요. (필수)"
        checked={agreed}
        disabled={submitting}
        onChange={(event) => setAgreed(event.target.checked)}
      />
      {submitting && submittingMessage && (
        <MessageArea role="status">{submittingMessage}</MessageArea>
      )}
      {errorMessage && (
        <MessageArea>
          <Alert tone="error">{errorMessage}</Alert>
        </MessageArea>
      )}
    </Modal>
  );
}
