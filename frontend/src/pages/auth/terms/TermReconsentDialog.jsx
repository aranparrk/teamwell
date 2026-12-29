import { useEffect, useId, useRef, useState } from "react";
import styled from "styled-components";
import { agreeToTerms, getTermConsents, getTerms } from "../../../api/authApi";
import { useAuth } from "../../../auth/AuthContext";
import { getErrorCode, getErrorMessage } from "../../../api/errorMessage";
import Alert from "../../../components/feedback/Alert";
import ErrorState from "../../../components/feedback/ErrorState";
import Spinner from "../../../components/feedback/Spinner";
import Button from "../../../components/form/Button";
import Checkbox from "../../../components/form/Checkbox";

// 공통 Modal에는 닫기 버튼이 늘 있어서, 닫을 수 없는 이 창은 같은 모양으로 따로 만든다.
const Dialog = styled.dialog`
  width: min(var(--layout-dialog-wide), calc(100% - var(--space-2xl)));
  padding: var(--space-xl);
  border: 1px solid var(--color-line);
  border-radius: var(--radius-lg);
  background: var(--color-surface);
  color: var(--color-text);
  box-shadow: var(--shadow-modal);

  &::backdrop {
    background: var(--color-backdrop);
    backdrop-filter: blur(2px);
  }
`;

const Header = styled.header`
  margin-block-end: var(--space-panel);
`;

const Title = styled.h2`
  font-size: var(--font-size-modal-title);
  line-height: var(--line-height-modal-title);
`;

const Description = styled.p`
  margin-block-start: var(--space-xs);
  color: var(--color-text-muted);
`;

const Footer = styled.footer`
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: var(--space-sm);
  margin-block-start: var(--space-xl);
`;

const Content = styled.div`
  display: grid;
  gap: var(--space-xl);
`;

const Term = styled.section`
  display: grid;
  gap: var(--space-sm);
  min-width: 0;
`;

const TermContent = styled.div`
  max-height: 24vh;
  padding: var(--space-lg);
  border: 1px solid var(--color-line);
  border-radius: var(--radius-sm);
  overflow-y: auto;
  white-space: pre-line;
  line-height: var(--line-height-body);
`;

// 아직 동의하지 않은 약관만 골라 본문을 붙인다.
async function loadPendingTerms() {
  const [consents, terms] = await Promise.all([getTermConsents(), getTerms()]);
  const pendingCodes = consents.items
    .filter(({ agreed }) => !agreed)
    .map(({ termCode }) => termCode);
  return terms.filter(({ termCode }) => pendingCodes.includes(termCode));
}

/**
 * 바뀐 약관을 보여 주고 다시 동의받는 창(API-AUTH-021·022). 열 때마다 새로 그려야 이전 체크가 남지 않는다.
 * 필수 약관이라 닫을 수 없고, 동의하지 않으려면 로그아웃한다.
 * @param {{ onAgreed: () => void }} props
 */
export default function TermReconsentDialog({ onAgreed }) {
  const { signOut } = useAuth();
  const dialogRef = useRef(null);
  const titleId = useId();
  const descriptionId = `${titleId}-description`;
  const [terms, setTerms] = useState(null);
  const [agreedCodes, setAgreedCodes] = useState([]);
  const [loadError, setLoadError] = useState("");
  const [submitError, setSubmitError] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [signingOut, setSigningOut] = useState(false);
  // 숫자가 바뀌면 약관을 다시 불러온다.
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog.open) {
      dialog.showModal();
    }
  }, []);

  useEffect(() => {
    let ignore = false;
    loadPendingTerms()
      .then((pendingTerms) => {
        if (!ignore) {
          setTerms(pendingTerms);
        }
      })
      .catch((error) => {
        if (!ignore) {
          setLoadError(getErrorMessage(error));
        }
      });
    return () => {
      ignore = true;
    };
  }, [attempt]);

  function reload() {
    setTerms(null);
    setAgreedCodes([]);
    setLoadError("");
    setAttempt((prev) => prev + 1);
  }

  function toggle(termCode, checked) {
    setAgreedCodes((prev) =>
      checked ? [...prev, termCode] : prev.filter((code) => code !== termCode),
    );
  }

  async function handleAgree() {
    setSubmitError("");
    setSubmitting(true);
    try {
      await agreeToTerms(
        terms
          .filter(({ termCode }) => agreedCodes.includes(termCode))
          .map(({ termCode, termVersion }) => ({ termCode, termVersion })),
      );
      onAgreed();
    } catch (error) {
      setSubmitError(getErrorMessage(error));
      setSubmitting(false);
      if (getErrorCode(error) === "CONSENT_VERSION_MISMATCH") {
        // 읽는 사이에 약관이 또 바뀌었다. 새 본문을 보여 주고 체크부터 다시 받는다.
        reload();
      }
    }
  }

  async function handleSignOut() {
    setSigningOut(true);
    await signOut();
  }

  // 다른 창에서 먼저 동의했으면 남은 약관이 없다.
  const nothingLeft = terms?.length === 0;
  const canAgree =
    agreedCodes.length > 0 &&
    terms?.every(
      ({ termCode, required }) => !required || agreedCodes.includes(termCode),
    );

  return (
    <Dialog
      ref={dialogRef}
      aria-labelledby={titleId}
      aria-describedby={descriptionId}
      onCancel={(event) => event.preventDefault()}
      // Esc를 거듭 누르면 브라우저가 창을 강제로 닫기도 해서 다시 연다.
      onClose={() => dialogRef.current?.showModal()}
    >
      <Header>
        <Title id={titleId}>약관 동의가 필요해요</Title>
        <Description id={descriptionId}>
          약관이 새로 바뀌었거나 아직 동의하지 않은 약관이 있어요. 필수 약관에
          동의해야 서비스를 이용할 수 있어요.
        </Description>
      </Header>
      <Content>
        {loadError && (
          <ErrorState
            title="약관을 불러오지 못했어요."
            description={loadError}
            onRetry={reload}
          />
        )}
        {!terms && !loadError && <Spinner label="약관을 불러오고 있어요." />}
        {nothingLeft && <p>이미 모든 약관에 동의했어요.</p>}
        {terms?.map(({ termCode, title, content, required }) => (
          <Term key={termCode} aria-label={title}>
            {/* 긴 본문을 키보드로도 내려 볼 수 있게 초점을 받는다. */}
            <TermContent tabIndex={0}>{content}</TermContent>
            <Checkbox
              label={`[${required ? "필수" : "선택"}] ${title}`}
              checked={agreedCodes.includes(termCode)}
              disabled={submitting || signingOut}
              onChange={(event) => toggle(termCode, event.target.checked)}
            />
          </Term>
        ))}
        {submitError && <Alert tone="error">{submitError}</Alert>}
      </Content>
      <Footer>
        <Button
          variant="secondary"
          disabled={submitting}
          loading={signingOut}
          onClick={handleSignOut}
        >
          로그아웃
        </Button>
        {nothingLeft ? (
          <Button onClick={onAgreed}>계속하기</Button>
        ) : (
          <Button
            disabled={!canAgree || signingOut}
            loading={submitting}
            onClick={handleAgree}
          >
            동의하기
          </Button>
        )}
      </Footer>
    </Dialog>
  );
}
