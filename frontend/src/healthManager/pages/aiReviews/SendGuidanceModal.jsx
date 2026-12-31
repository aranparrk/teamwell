import { useState } from "react";
import { getErrorMessage } from "../../../api/errorMessage";
import { sendFollowUpGuidance } from "../../../api/followUpDraftApi";
import Alert from "../../../components/feedback/Alert";
import Modal from "../../../components/feedback/Modal";
import Button from "../../../components/form/Button";
import Checkbox from "../../../components/form/Checkbox";
import FormField from "../../../components/form/FormField";
import Input from "../../../components/form/Input";
import { Stack } from "../../components/ui";
import { hasSuspectedJudgment } from "../../rules";
import {
  DEFAULT_GUIDANCE_TITLE,
  GUIDANCE_TITLE_MAX_LENGTH,
} from "./aiReviewLabels";

/**
 * 안내 보내기·재안내 창. 안내 전(PENDING) 건의 첫 발송에서만 "병원 검사가 필요한지"를 묻는다.
 * 질환의심 판정이 있으면 기본으로 체크하고, 유질환자이면 체크하지 않는다.
 * 서버 답이 오기 전에는 버튼을 막아 두 번 눌리지 않게 한다. 발송에 실패(FAILED)하면 성공으로 보이지 않게 오류를 보여 준다.
 * @param {{ detail: object, caseStatus: string, onClose: () => void, onSent: (result: object) => void }} props
 */
export default function SendGuidanceModal({
  detail,
  caseStatus,
  onClose,
  onSent,
}) {
  const isFirstSend = caseStatus === "PENDING";
  const [title, setTitle] = useState(DEFAULT_GUIDANCE_TITLE);
  const [needsAdditionalExam, setNeedsAdditionalExam] = useState(
    () =>
      hasSuspectedJudgment(detail.judgments) &&
      !detail.judgments.includes("UNDER_TREATMENT"),
  );
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const submit = async () => {
    const trimmed = title.trim();
    if (!trimmed) {
      setError("안내 제목을 입력해 주세요.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      const result = await sendFollowUpGuidance(detail.caseId, {
        draftId: detail.draftId,
        title: trimmed,
        ...(isFirstSend && { needsAdditionalExam }),
      });
      if (result.deliveryStatus !== "SENT") {
        setError(
          "안내를 직원에게 보내지 못했어요. 알림은 기록됐지만 전달되지 않았어요. 잠시 뒤 다시 보내 주세요.",
        );
        return;
      }
      onSent(result);
    } catch (requestError) {
      setError(getErrorMessage(requestError));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal
      open
      title={isFirstSend ? "안내 보내기" : "재안내 보내기"}
      description={`${detail.employeeName}님에게 검토를 마친 안내문을 알림으로 보내요.`}
      onClose={onClose}
      actions={
        <Button disabled={busy} onClick={submit}>
          {isFirstSend ? "보내기" : "다시 보내기"}
        </Button>
      }
    >
      <Stack $gap="sm">
        <FormField
          label="안내 제목"
          required
          helperText={`${title.length} / ${GUIDANCE_TITLE_MAX_LENGTH}자`}
        >
          <Input
            value={title}
            maxLength={GUIDANCE_TITLE_MAX_LENGTH}
            disabled={busy}
            onChange={(event) => setTitle(event.target.value)}
          />
        </FormField>
        {isFirstSend && (
          <Checkbox
            label="병원 검사가 필요해요 (보내면 병원 검사 결과지 제출 기한이 정해져요)"
            checked={needsAdditionalExam}
            disabled={busy}
            onChange={(event) => setNeedsAdditionalExam(event.target.checked)}
          />
        )}
        {error && <Alert tone="error">{error}</Alert>}
      </Stack>
    </Modal>
  );
}
