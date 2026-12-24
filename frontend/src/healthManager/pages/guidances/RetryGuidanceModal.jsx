import { useState } from "react";
import { getErrorMessage } from "../../../api/errorMessage";
import { retryNotificationDelivery } from "../../../api/followUpGuidanceApi";
import Alert from "../../../components/feedback/Alert";
import Modal from "../../../components/feedback/Modal";
import Button from "../../../components/form/Button";
import Radio from "../../../components/form/Radio";
import { Muted, Stack } from "../../components/ui";

/**
 * 실패한 안내를 같은 안내로 다시 보내는 창. 안내 전(PENDING) 건의 처음 안내는 성공하면 처음 보낼 때와 똑같이
 * 관리 중으로 바뀌고 병원 검사가 필요하면 추가검진이 생기므로, 병원 검사가 필요한지 꼭 고르게 한다(기본값 없음).
 * 서버 답이 오기 전에는 버튼을 막아 두 번 눌리지 않게 한다. 다시 보내도 실패(FAILED)하면 성공으로 보이지 않게 오류를 보여 준다.
 * onChanged는 서버 상태가 바뀌었을 수 있을 때(또 실패해 기록이 쌓였거나 409) 목록을 다시 받게 알려 준다.
 * @param {{ target: { notificationId: number, employeeName: string, caseStatus: string }, onClose: () => void, onSent: (result: object) => void, onChanged: () => void }} props
 */
export default function RetryGuidanceModal({
  target,
  onClose,
  onSent,
  onChanged,
}) {
  const isFirstSend = target.caseStatus === "PENDING";
  const [needsAdditionalExam, setNeedsAdditionalExam] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const submit = async () => {
    setBusy(true);
    setError("");
    try {
      const result = await retryNotificationDelivery(
        target.notificationId,
        isFirstSend ? { needsAdditionalExam } : undefined,
      );
      if (result.deliveryStatus !== "SENT") {
        setError(
          "다시 보냈지만 이번에도 직원에게 전달되지 못했어요. 시도 기록은 남았어요. 잠시 뒤 다시 보내 주세요.",
        );
        onChanged();
        return;
      }
      onSent(result);
    } catch (requestError) {
      setError(getErrorMessage(requestError));
      // 이미 보냈거나 닫힌 건이면 목록의 상태가 오래된 것이라 다시 받는다.
      if (requestError?.response?.status === 409) onChanged();
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal
      open
      title="안내 다시 보내기"
      description={`${target.employeeName}님에게 보내지 못한 안내를 같은 안내로 다시 보내요.`}
      onClose={onClose}
      actions={
        <Button
          disabled={busy || (isFirstSend && needsAdditionalExam === null)}
          onClick={submit}
        >
          다시 보내기
        </Button>
      }
    >
      <Stack $gap="sm">
        {isFirstSend && (
          <Stack $gap="sm">
            <Muted>
              처음 보내는 안내예요. 성공하면 관리 중으로 바뀌고, 병원 검사가
              필요하면 결과지 제출 기한이 정해져요. 처음에 정한 값은 저장되지
              않아서 다시 골라 주세요.
            </Muted>
            <Radio
              name="needsAdditionalExam"
              label="병원 검사가 필요해요"
              checked={needsAdditionalExam === true}
              disabled={busy}
              onChange={() => setNeedsAdditionalExam(true)}
            />
            <Radio
              name="needsAdditionalExam"
              label="병원 검사는 필요하지 않아요"
              checked={needsAdditionalExam === false}
              disabled={busy}
              onChange={() => setNeedsAdditionalExam(false)}
            />
          </Stack>
        )}
        {error && <Alert tone="error">{error}</Alert>}
      </Stack>
    </Modal>
  );
}
