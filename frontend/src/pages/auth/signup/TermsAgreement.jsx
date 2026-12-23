import { useState } from "react";
import styled from "styled-components";
import Divider from "../../../components/display/Divider";
import Modal from "../../../components/feedback/Modal";
import Button from "../../../components/form/Button";
import Checkbox from "../../../components/form/Checkbox";

const Group = styled.fieldset`
  display: grid;
  gap: var(--space-sm);
  min-width: 0;
  padding: var(--space-lg);
  border: 1px solid var(--color-line);
  border-radius: var(--radius-sm);
`;

const Row = styled.div`
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-sm);
`;

const TermContent = styled.div`
  max-height: 50vh;
  overflow-y: auto;
  white-space: pre-line;
  line-height: var(--line-height-body);
`;

/**
 * 약관 동의 묶음. 약관마다 따로 동의하고 본문을 볼 수 있다.
 * @param {{ terms: Array<object>, agreedCodes: string[], onChange: (codes: string[]) => void }} props
 */
export default function TermsAgreement({ terms, agreedCodes, onChange }) {
  const [openedTerm, setOpenedTerm] = useState(null);
  const allAgreed = terms.every(({ termCode }) =>
    agreedCodes.includes(termCode),
  );

  function toggle(termCode, checked) {
    onChange(
      checked
        ? [...agreedCodes, termCode]
        : agreedCodes.filter((code) => code !== termCode),
    );
  }

  return (
    <Group aria-label="약관 동의">
      <Checkbox
        label={<strong>모두 동의합니다</strong>}
        checked={allAgreed}
        onChange={(event) =>
          onChange(
            event.target.checked ? terms.map(({ termCode }) => termCode) : [],
          )
        }
      />
      <Divider />
      {terms.map((term) => (
        <Row key={term.termCode}>
          <Checkbox
            label={`[${term.required ? "필수" : "선택"}] ${term.title}`}
            checked={agreedCodes.includes(term.termCode)}
            onChange={(event) => toggle(term.termCode, event.target.checked)}
          />
          <Button
            variant="ghost"
            size="sm"
            aria-label={`${term.title} 내용 보기`}
            onClick={() => setOpenedTerm(term)}
          >
            보기
          </Button>
        </Row>
      ))}
      <Modal
        open={openedTerm !== null}
        title={openedTerm?.title}
        size="lg"
        onClose={() => setOpenedTerm(null)}
      >
        {/* 긴 본문을 키보드로도 내려 볼 수 있게 초점을 받는다. */}
        <TermContent tabIndex={0}>{openedTerm?.content}</TermContent>
      </Modal>
    </Group>
  );
}
