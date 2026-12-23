import { useState } from "react";
import Alert from "../../../components/feedback/Alert";
import Modal from "../../../components/feedback/Modal";
import Button from "../../../components/form/Button";
import FormField from "../../../components/form/FormField";
import Textarea from "../../../components/form/Textarea";
import { createFollowUpCase } from "../../../api/followUpApi";
import { getErrorMessage } from "../../../api/errorMessage";
import { Stack } from "../../components/ui";
import { DESIGNATION_REASON_MAX_LENGTH } from "./followUpLabels";

// 서버 답이 "이미 지정됨"(409)이거나 "찾을 수 없음"(404)이면 목록이 낡았다는 뜻이라, 닫을 때 목록을 다시 받아요.
const STALE_STATUSES = [404, 409];

/**
 * 후보를 사후관리 대상으로 지정하는 창. 지정 사유가 필수이고, 담당자는 따로 고르지 않으면 지정한 사람이에요.
 * 서버 답이 오기 전에는 버튼을 막아 두 번 눌리지 않게 한다.
 * @param {{ candidate: object, onClose: (options: { refresh: boolean }) => void, onDesignated: (candidate: object) => void }} props
 */
export default function DesignateModal({ candidate, onClose, onDesignated }) {
  const [reason, setReason] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [stale, setStale] = useState(false);

  const submit = async () => {
    const trimmed = reason.trim();
    if (!trimmed) {
      setError("지정 사유를 입력해 주세요.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      await createFollowUpCase({
        submissionId: candidate.submissionId,
        designationReason: trimmed,
      });
      onDesignated(candidate);
    } catch (requestError) {
      setError(getErrorMessage(requestError));
      setStale(STALE_STATUSES.includes(requestError?.response?.status));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal
      open
      title="사후관리 대상으로 지정"
      description={`${candidate.employeeName}님(${candidate.employeeNo})을 사후관리 대상으로 지정해요. 담당자는 지정한 분이에요.`}
      onClose={() => onClose({ refresh: stale })}
      actions={
        <Button disabled={busy} onClick={submit}>
          지정하기
        </Button>
      }
    >
      <Stack $gap="sm">
        <FormField
          label="지정 사유"
          required
          helperText={`${reason.length} / ${DESIGNATION_REASON_MAX_LENGTH}자`}
        >
          <Textarea
            value={reason}
            maxLength={DESIGNATION_REASON_MAX_LENGTH}
            disabled={busy}
            onChange={(event) => setReason(event.target.value)}
          />
        </FormField>
        {error && <Alert tone="error">{error}</Alert>}
      </Stack>
    </Modal>
  );
}
