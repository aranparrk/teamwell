import { useEffect, useState } from "react";
import styled from "styled-components";
import { getTermConsents } from "../../api/authApi";
import { getErrorMessage } from "../../api/errorMessage";
import StatusBadge from "../../components/display/StatusBadge";
import Alert from "../../components/feedback/Alert";
import ErrorState from "../../components/feedback/ErrorState";
import Skeleton from "../../components/feedback/Skeleton";
import Button from "../../components/form/Button";
import TermReconsentDialog from "../auth/terms/TermReconsentDialog";
import formatDateTime from "./formatDateTime";

const Container = styled.div`
  display: grid;
  gap: var(--space-lg);
`;

const List = styled.ul`
  display: grid;
  gap: var(--space-lg);
  margin: 0;
  padding: 0;
  list-style: none;
`;

const Row = styled.li`
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-md);
`;

const Detail = styled.p`
  color: var(--color-text-muted);
  font-size: var(--font-size-caption);
  line-height: var(--line-height-caption);
`;

/**
 * 약관 동의 내역(API-AUTH-021). 지금 약관에 동의하지 않은 것이 있으면 여기서 다시 동의할 수 있다.
 */
export default function TermConsentList() {
  const [consents, setConsents] = useState(null);
  const [errorMessage, setErrorMessage] = useState("");
  const [dialogOpen, setDialogOpen] = useState(false);
  const [completed, setCompleted] = useState(false);
  // 숫자가 바뀌면 동의 내역을 다시 불러온다.
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let ignore = false;
    getTermConsents()
      .then((data) => {
        if (!ignore) {
          setConsents(data);
        }
      })
      .catch((error) => {
        if (!ignore) {
          setErrorMessage(getErrorMessage(error));
        }
      });
    return () => {
      ignore = true;
    };
  }, [attempt]);

  function reload() {
    setErrorMessage("");
    setAttempt((prev) => prev + 1);
  }

  function handleAgreed() {
    setDialogOpen(false);
    setCompleted(true);
    reload();
  }

  if (errorMessage) {
    return (
      <ErrorState
        title="약관 동의 내역을 불러오지 못했어요."
        description={errorMessage}
        onRetry={reload}
      />
    );
  }
  if (!consents) {
    return <Skeleton height="var(--layout-chart-height)" />;
  }

  return (
    <Container>
      <List>
        {consents.items.map(
          ({ termCode, termVersion, title, required, agreed, agreedAt }) => (
            <Row key={termCode}>
              <div>
                <p>{`[${required ? "필수" : "선택"}] ${title}`}</p>
                <Detail>
                  {agreed
                    ? `${termVersion} · ${formatDateTime(agreedAt)} 동의`
                    : `${termVersion} · 아직 동의하지 않았어요`}
                </Detail>
              </div>
              <StatusBadge tone={agreed ? "success" : "warning"}>
                {agreed ? "동의함" : "동의 필요"}
              </StatusBadge>
            </Row>
          ),
        )}
      </List>
      {completed && <Alert tone="success">약관에 동의했어요.</Alert>}
      {consents.items.some(({ agreed }) => !agreed) && (
        <Button onClick={() => setDialogOpen(true)}>
          약관 확인하고 동의하기
        </Button>
      )}
      {dialogOpen && <TermReconsentDialog onAgreed={handleAgreed} />}
    </Container>
  );
}
