import { useState } from "react";
import { useNavigate } from "react-router";
import Alert from "../../../components/feedback/Alert";
import Button from "../../../components/form/Button";
import { getErrorMessage } from "../../../api/errorMessage";
import {
  createFollowUpDraft,
  createManualFollowUpDraft,
} from "../../../api/followUpDraftApi";
import { Muted, Row, Stack } from "../../components/ui";
import { PATHS } from "../../paths";

const MANUAL_HINT = "기다리지 않고 직접 작성해서 보낼 수도 있어요.";

/**
 * "AI 초안 만들기"와 "직접 작성하기". 하나를 누르면 둘 다 막고, 만들어지면 검토 화면에서 그 글을 바로 연다.
 * AI는 답할 때까지 최대 1분 걸린다. 실패하면 서버 문구를 보여 주고, AI 실패에는 직접 작성 안내를 덧붙인다.
 */
export default function DraftCreateActions({ caseId }) {
  const navigate = useNavigate();
  const [busy, setBusy] = useState(null);
  const [error, setError] = useState(null);

  const run = async (kind, request) => {
    setBusy(kind);
    setError(null);
    try {
      const { draftId } = await request(caseId);
      navigate(PATHS.AI_REVIEW, { state: { draftId } });
    } catch (requestError) {
      setError({ kind, message: getErrorMessage(requestError) });
      setBusy(null);
    }
  };

  return (
    <Stack $gap="sm">
      <Row>
        <Button
          disabled={busy !== null}
          onClick={() => run("ai", createFollowUpDraft)}
        >
          AI 초안 만들기
        </Button>
        <Button
          variant="secondary"
          disabled={busy !== null}
          onClick={() => run("manual", createManualFollowUpDraft)}
        >
          직접 작성하기
        </Button>
        {busy === "ai" && (
          <Muted>AI가 초안을 만들고 있어요. 최대 1분 걸려요.</Muted>
        )}
      </Row>
      {error && <Alert tone="error">{error.message}</Alert>}
      {error?.kind === "ai" && <Muted>{MANUAL_HINT}</Muted>}
    </Stack>
  );
}
