import { useState } from "react";
import Alert from "../../../components/feedback/Alert";
import Modal from "../../../components/feedback/Modal";
import Button from "../../../components/form/Button";
import FormField from "../../../components/form/FormField";
import Textarea from "../../../components/form/Textarea";
import { closeFollowUpCase } from "../../../api/followUpApi";
import { getErrorMessage } from "../../../api/errorMessage";
import { Muted, Row, Stack } from "../../components/ui";
import {
  CLOSURE_NOTE_MAX_LENGTH,
  hasUnapprovedAdditionalExam,
} from "./followUpLabels";

// 서버 답이 "지금 상태에서는 할 수 없음"(409)이거나 "찾을 수 없음"(404)이면 화면이 낡았다는 뜻이에요.
const STALE_STATUSES = [404, 409];

const ACTIONS = {
  COMPLETED: {
    title: "관리 완료",
    submitLabel: "관리 완료로 바꾸기",
    description:
      "확인이 끝난 건을 관리 완료로 닫아요. 닫은 뒤에는 되돌릴 수 없어요.",
    noteLabel: "확인한 내용 (선택)",
    placeholder: "예: 확진검사 결과 확인함",
  },
  CANCELED: {
    title: "지정 취소",
    submitLabel: "지정 취소하기",
    description:
      "안내를 보내기 전에 잘못 지정한 건을 취소해요. 건은 지워지지 않고 기록이 남으며, 취소한 뒤에는 되돌릴 수 없어요. 같은 검진 건은 다시 지정할 수 있어요.",
    noteLabel: "취소 사유 (선택)",
    placeholder: "예: 다른 직원으로 잘못 지정함",
  },
};

// 상태별로 할 수 있는 처리. 관리 중은 완료만, 안내 전은 취소만 된다(서버 규칙과 같다).
const AVAILABLE_ACTIONS = { IN_PROGRESS: "COMPLETED", PENDING: "CANCELED" };

function CloseModal({ detail, action, onClose, onClosed }) {
  const [note, setNote] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [stale, setStale] = useState(false);
  const labels = ACTIONS[action];
  const needsConfirm =
    action === "COMPLETED" &&
    hasUnapprovedAdditionalExam(detail.additionalExams);

  const submit = async () => {
    setBusy(true);
    setError("");
    const trimmed = note.trim();
    try {
      const result = await closeFollowUpCase(detail.caseId, {
        status: action,
        ...(trimmed && { closureNote: trimmed }),
      });
      onClosed(result, trimmed || null);
    } catch (requestError) {
      setError(getErrorMessage(requestError));
      setStale(STALE_STATUSES.includes(requestError?.response?.status));
      setBusy(false);
    }
  };

  return (
    <Modal
      open
      title={labels.title}
      description={labels.description}
      // 요청을 보내는 동안 닫으면 결과를 놓치니 닫히지 않게 한다.
      onClose={() => {
        if (!busy) onClose({ refresh: stale });
      }}
      actions={
        <Button
          variant={action === "CANCELED" ? "danger" : "primary"}
          disabled={busy || stale}
          onClick={submit}
        >
          {needsConfirm ? "그래도 닫기" : labels.submitLabel}
        </Button>
      }
    >
      <Stack $gap="sm">
        {needsConfirm && (
          <Alert tone="warning">
            추가검진 결과지가 아직 승인되지 않았어요. 그래도 닫을까요?
          </Alert>
        )}
        <FormField
          label={labels.noteLabel}
          helperText={`${note.length} / ${CLOSURE_NOTE_MAX_LENGTH}자`}
        >
          <Textarea
            value={note}
            maxLength={CLOSURE_NOTE_MAX_LENGTH}
            placeholder={labels.placeholder}
            disabled={busy}
            onChange={(event) => setNote(event.target.value)}
          />
        </FormField>
        {error && <Alert tone="error">{error}</Alert>}
        {stale && (
          <Muted>창을 닫으면 목록을 새로 불러와요. 다시 확인해 주세요.</Muted>
        )}
      </Stack>
    </Modal>
  );
}

/**
 * 사후관리 상세 창의 "관리 완료"·"지정 취소" 버튼(API-HEALTH-010).
 * 관리 중인 건은 관리 완료만, 안내 전인 건은 지정 취소만 할 수 있고, 닫힌 건에는 버튼이 없어요.
 * @param {{ detail: object, onClosed: (result: object, note: string|null) => void, onStale: () => void }} props
 */
export default function CloseCaseActions({ detail, onClosed, onStale }) {
  const [action, setAction] = useState(null);

  const availableAction = AVAILABLE_ACTIONS[detail.status];
  if (!availableAction) return null;

  return (
    <>
      <Row>
        <Button
          variant={availableAction === "CANCELED" ? "danger" : "primary"}
          onClick={() => setAction(availableAction)}
        >
          {ACTIONS[availableAction].title}
        </Button>
      </Row>
      {action && (
        <CloseModal
          detail={detail}
          action={action}
          onClose={({ refresh }) => {
            setAction(null);
            if (refresh) onStale();
          }}
          onClosed={(result, note) => {
            setAction(null);
            onClosed(result, note);
          }}
        />
      )}
    </>
  );
}
